package com.huagong.erp.platform.approval.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.approval.dto.ApprovalInstanceView;
import com.huagong.erp.platform.approval.dto.ApprovalQuery;
import com.huagong.erp.platform.approval.dto.ApprovalTaskView;
import com.huagong.erp.platform.approval.entity.SysApprovalFlow;
import com.huagong.erp.platform.approval.entity.SysApprovalFlowStep;
import com.huagong.erp.platform.approval.entity.SysApprovalInstance;
import com.huagong.erp.platform.approval.entity.SysApprovalTask;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowStepMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalInstanceMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalTaskMapper;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.integration.webhook.service.WebhookService;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApprovalService {

    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String CANCELLED = "CANCELLED";

    private final SysApprovalFlowMapper flowMapper;
    private final SysApprovalFlowStepMapper stepMapper;
    private final SysApprovalInstanceMapper instanceMapper;
    private final SysApprovalTaskMapper taskMapper;
    private final SysUserMapper userMapper;
    private final WebhookService webhookService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${app.approval.enabled:true}")
    private boolean approvalEnabled;

    /**
     * 根据业务类型与金额匹配审批流程；无匹配流程时返回 null，业务按原逻辑直接执行。
     */
    @Transactional
    public Long start(String bizType, Long bizId, String bizNo, String title, BigDecimal amount, String payload) {
        if (!approvalEnabled) {
            return null;
        }
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;
        SysApprovalFlow flow = flowMapper.selectOne(Wrappers.<SysApprovalFlow>lambdaQuery()
                .eq(SysApprovalFlow::getBizType, bizType)
                .eq(SysApprovalFlow::getEnabled, 1)
                .le(SysApprovalFlow::getMinAmount, value)
                .orderByDesc(SysApprovalFlow::getMinAmount)
                .last("limit 1"));
        if (flow == null) {
            return null;
        }
        Long pending = instanceMapper.selectCount(Wrappers.<SysApprovalInstance>lambdaQuery()
                .eq(SysApprovalInstance::getBizType, bizType)
                .eq(SysApprovalInstance::getBizId, bizId)
                .eq(SysApprovalInstance::getStatus, PENDING));
        if (pending != null && pending > 0) {
            throw BizException.conflict("该业务已有待审批记录");
        }
        List<SysApprovalFlowStep> steps = steps(flow.getId()).stream()
                .filter(step -> matches(step, value))
                .toList();
        if (steps.isEmpty()) {
            throw BizException.conflict("没有满足金额条件的审批步骤");
        }
        LoginUser user = CurrentUser.get();
        SysApprovalInstance instance = new SysApprovalInstance();
        instance.setFlowId(flow.getId());
        instance.setBizType(bizType);
        instance.setBizId(bizId);
        instance.setBizNo(bizNo);
        instance.setTitle(title);
        instance.setAmount(value);
        instance.setApplicantId(user == null ? null : user.id());
        instance.setPayload(payload);
        instance.setStatus(PENDING);
        instance.setCurrentStep(1);
        instance.setTotalSteps(steps.size());
        instanceMapper.insert(instance);
        createTask(instance.getId(), steps.get(0).getStepNo(), steps.get(0).getRoleCode());
        webhookService.notify("APPROVAL_PENDING", "待审批：" + title,
                "单号 " + bizNo + "，金额 " + value.stripTrailingZeros().toPlainString());
        return instance.getId();
    }

    public PageResult<ApprovalInstanceView> page(ApprovalQuery query) {
        var wrapper = Wrappers.<SysApprovalInstance>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysApprovalInstance::getTitle, keyword)
                    .or().like(SysApprovalInstance::getBizNo, keyword));
        }
        if (StringUtils.hasText(query.getBizType())) {
            wrapper.eq(SysApprovalInstance::getBizType, query.getBizType());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(SysApprovalInstance::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(SysApprovalInstance::getCreatedAt).orderByDesc(SysApprovalInstance::getId);
        Page<SysApprovalInstance> page = instanceMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public ApprovalInstanceView view(Long id) {
        return toView(require(id));
    }

    @Transactional
    public void approve(Long id, String comment) {
        decide(id, true, comment);
    }

    @Transactional
    public void reject(Long id, String comment) {
        decide(id, false, comment);
    }

    /**
     * All-or-nothing batch decision. Any instance the caller cannot act on
     * rolls the whole batch back.
     */
    @Transactional
    public int batchDecide(List<Long> ids, boolean approved, String comment) {
        for (Long id : ids) {
            decide(id, approved, comment);
        }
        return ids.size();
    }

    /**
     * Cancels a pending approval instance for a business document that was
     * withdrawn by its owner. Already completed instances are left untouched.
     */
    @Transactional
    public void cancel(String bizType, Long bizId) {
        SysApprovalInstance instance = instanceMapper.selectOne(
                Wrappers.<SysApprovalInstance>lambdaQuery()
                        .eq(SysApprovalInstance::getBizType, bizType)
                        .eq(SysApprovalInstance::getBizId, bizId)
                        .eq(SysApprovalInstance::getStatus, PENDING)
                        .last("limit 1"));
        if (instance == null) {
            return;
        }
        instance.setStatus(CANCELLED);
        instance.setCompletedAt(LocalDateTime.now());
        instanceMapper.updateById(instance);
        taskMapper.update(null, Wrappers.<SysApprovalTask>lambdaUpdate()
                .eq(SysApprovalTask::getInstanceId, instance.getId())
                .eq(SysApprovalTask::getStatus, PENDING)
                .set(SysApprovalTask::getStatus, CANCELLED));
    }

    private void decide(Long id, boolean approved, String comment) {
        SysApprovalInstance instance = require(id);
        if (!PENDING.equals(instance.getStatus())) {
            throw BizException.conflict("审批已结束");
        }
        SysApprovalTask task = currentTask(instance);
        LoginUser user = CurrentUser.require();
        if (!canAct(user, task)) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前用户无权审批该节点");
        }
        task.setStatus(approved ? APPROVED : REJECTED);
        task.setApproverId(user.id());
        task.setComment(comment);
        task.setActedAt(LocalDateTime.now());
        taskMapper.updateById(task);

        if (!approved) {
            instance.setStatus(REJECTED);
            instance.setCompletedAt(LocalDateTime.now());
            instanceMapper.updateById(instance);
            publish(instance, false, comment);
            return;
        }
        List<SysApprovalFlowStep> applicable = steps(instance.getFlowId()).stream()
                .filter(step -> matches(step, instance.getAmount()))
                .toList();
        int position = instance.getCurrentStep();
        if (position < applicable.size()) {
            SysApprovalFlowStep next = applicable.get(position);
            instance.setCurrentStep(position + 1);
            instance.setTotalSteps(applicable.size());
            instanceMapper.updateById(instance);
            createTask(instance.getId(), next.getStepNo(), next.getRoleCode());
            return;
        }
        instance.setStatus(APPROVED);
        instance.setCompletedAt(LocalDateTime.now());
        instanceMapper.updateById(instance);
        publish(instance, true, comment);
    }

    private void publish(SysApprovalInstance instance, boolean approved, String comment) {
        eventPublisher.publishEvent(new ApprovalDecidedEvent(instance.getBizType(), instance.getBizId(),
                approved, comment, instance.getPayload()));
    }

    private SysApprovalTask currentTask(SysApprovalInstance instance) {
        SysApprovalTask task = taskMapper.selectOne(Wrappers.<SysApprovalTask>lambdaQuery()
                .eq(SysApprovalTask::getInstanceId, instance.getId())
                .eq(SysApprovalTask::getStatus, PENDING)
                .orderByDesc(SysApprovalTask::getId)
                .last("limit 1"));
        if (task == null) {
            throw BizException.conflict("当前审批节点不存在");
        }
        return task;
    }

    private boolean canAct(LoginUser user, SysApprovalTask task) {
        return user.roles().contains("R_SUPER") || user.roles().contains(task.getRoleCode());
    }

    private void createTask(Long instanceId, int stepNo, String roleCode) {
        SysApprovalTask task = new SysApprovalTask();
        task.setInstanceId(instanceId);
        task.setStepNo(stepNo);
        task.setRoleCode(roleCode);
        task.setStatus(PENDING);
        taskMapper.insert(task);
    }

    private boolean matches(SysApprovalFlowStep step, BigDecimal amount) {
        String operator = step.getConditionOperator();
        if (operator == null || operator.isBlank() || "ALWAYS".equalsIgnoreCase(operator)) {
            return true;
        }
        BigDecimal threshold = step.getConditionAmount();
        if (threshold == null) {
            return false;
        }
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;
        int cmp = value.compareTo(threshold);
        return switch (operator.toUpperCase()) {
            case "GT" -> cmp > 0;
            case "GTE" -> cmp >= 0;
            case "LT" -> cmp < 0;
            case "LTE" -> cmp <= 0;
            case "EQ" -> cmp == 0;
            case "NE" -> cmp != 0;
            default -> false;
        };
    }

    private List<SysApprovalFlowStep> steps(Long flowId) {
        return stepMapper.selectList(Wrappers.<SysApprovalFlowStep>lambdaQuery()
                .eq(SysApprovalFlowStep::getFlowId, flowId)
                .orderByAsc(SysApprovalFlowStep::getStepNo));
    }

    private SysApprovalInstance require(Long id) {
        SysApprovalInstance instance = instanceMapper.selectById(id);
        if (instance == null) {
            throw BizException.notFound("审批记录不存在");
        }
        return instance;
    }

    private List<ApprovalInstanceView> toViews(List<SysApprovalInstance> instances) {
        if (instances.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = instances.stream().map(SysApprovalInstance::getId).collect(Collectors.toSet());
        List<SysApprovalTask> tasks = taskMapper.selectList(Wrappers.<SysApprovalTask>lambdaQuery()
                .in(SysApprovalTask::getInstanceId, ids)
                .orderByAsc(SysApprovalTask::getStepNo));
        Map<Long, List<SysApprovalTask>> byInstance = tasks.stream()
                .collect(Collectors.groupingBy(SysApprovalTask::getInstanceId));
        Map<Long, SysUser> users = users(instances.stream().map(SysApprovalInstance::getApplicantId).toList(),
                tasks.stream().map(SysApprovalTask::getApproverId).toList());
        Set<String> roles = currentRoles();
        return instances.stream().map(instance -> {
            List<SysApprovalTask> instanceTasks = byInstance.getOrDefault(instance.getId(), List.of());
            SysUser applicant = instance.getApplicantId() == null ? null : users.get(instance.getApplicantId());
            List<ApprovalTaskView> taskViews = instanceTasks.stream()
                    .map(task -> new ApprovalTaskView(task.getId(), task.getStepNo(), task.getRoleCode(),
                            task.getStatus(), task.getApproverId(),
                            task.getApproverId() == null || users.get(task.getApproverId()) == null ? null
                                    : displayName(users.get(task.getApproverId())),
                            task.getComment(), task.getActedAt()))
                    .toList();
            boolean canApprove = PENDING.equals(instance.getStatus())
                    && instanceTasks.stream().anyMatch(task -> task.getStepNo().equals(instance.getCurrentStep())
                    && task.getStatus().equals(PENDING)
                    && (roles.contains("R_SUPER") || roles.contains(task.getRoleCode())));
            return new ApprovalInstanceView(instance.getId(), instance.getBizType(), instance.getBizId(),
                    instance.getBizNo(), instance.getTitle(), instance.getAmount(), instance.getApplicantId(),
                    applicant == null ? null : displayName(applicant), instance.getStatus(),
                    instance.getCurrentStep(), instance.getTotalSteps(), instance.getCreatedAt(),
                    instance.getCompletedAt(), canApprove, taskViews);
        }).toList();
    }

    private ApprovalInstanceView toView(SysApprovalInstance instance) {
        return toViews(List.of(instance)).get(0);
    }

    private Map<Long, SysUser> users(List<Long> applicants, List<Long> approvers) {
        Set<Long> ids = new java.util.HashSet<>();
        applicants.stream().filter(Objects::nonNull).forEach(ids::add);
        approvers.stream().filter(Objects::nonNull).forEach(ids::add);
        return ids.isEmpty() ? Map.of() : userMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getId, user -> user));
    }

    private String displayName(SysUser user) {
        return user.getRealName() == null ? user.getUsername() : user.getRealName();
    }

    private Set<String> currentRoles() {
        LoginUser user = CurrentUser.get();
        return user == null ? Set.of() : Set.copyOf(user.roles());
    }
}
