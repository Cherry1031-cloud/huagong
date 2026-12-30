package com.huagong.erp.platform.approval.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.approval.dto.ApprovalInstanceView;
import com.huagong.erp.platform.approval.dto.ApprovalQuery;
import com.huagong.erp.platform.approval.dto.ApprovalTaskView;
import com.huagong.erp.platform.approval.entity.SysApprovalFlow;
import com.huagong.erp.platform.approval.entity.SysApprovalFlowStep;
import com.huagong.erp.platform.approval.entity.SysApprovalInstance;
import com.huagong.erp.platform.approval.entity.SysApprovalTask;
import com.huagong.erp.platform.approval.client.ApprovalRemoteClient;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.event.ApprovalFlowChangedEvent;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowStepMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalInstanceMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalTaskMapper;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.integration.webhook.service.WebhookService;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);

    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String CANCELLED = "CANCELLED";

    /** Business types whose pending approvals can be withdrawn safely back to their pre-submit status. */
    public static final Set<String> WITHDRAWABLE_BIZ_TYPES = Set.of(
            "EXPENSE_REIMBURSEMENT", "PURCHASE_ORDER", "SALES_RETURN", "LEAVE_REQUEST", "ATTENDANCE_APPLY",
            "PERFORMANCE", "QUOTATION", "PURCHASE_RETURN", "STOCKTAKE", "CONTRACT", "CONTRACT_DISCOUNT",
            "PAYABLE_PAYMENT", "RECEIVABLE_RECEIVE");

    private final SysApprovalFlowMapper flowMapper;
    private final SysApprovalFlowStepMapper stepMapper;
    private final SysApprovalInstanceMapper instanceMapper;
    private final EmployeeDirectory employeeDirectory;
    private final SysApprovalTaskMapper taskMapper;
    private final SysUserMapper userMapper;
    private final WebhookService webhookService;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;
    private final ApprovalRemoteClient approvalRemoteClient;
    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;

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
        if (approvalRemoteClient.enabled()) {
            return approvalRemoteClient.start(bizType, bizId, bizNo, title, amount, payload);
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
        ConditionContext conditions = new ConditionContext(bizType, bizNo, value, payloadFields(payload));
        List<SysApprovalFlowStep> steps = steps(flow.getId()).stream()
                .filter(step -> matches(step, conditions))
                .toList();
        if (steps.isEmpty()) {
            throw BizException.conflict("没有满足条件的审批步骤，请检查流程条件配置或添加无条件兜底步骤");
        }
        for (SysApprovalFlowStep step : steps) {
            if (isAll(step) && eligibleUserIds(step.getRoleCode()).isEmpty()) {
                throw BizException.conflict("会签步骤没有可审批用户：" + step.getRoleCode());
            }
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
        employeeDirectory.fill(instance, user == null ? null : user.id());
        instance.setPayload(payload);
        instance.setStatus(PENDING);
        instance.setCurrentStep(1);
        instance.setTotalSteps(steps.size());
        instanceMapper.insert(instance);
        enterStep(instance, steps.get(0));
        eventPublisher.publishEvent(new ApprovalFlowChangedEvent(instance.getId(),
                TenantContext.getOrDefault(), PENDING, null));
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
        String viewType = query.getViewType() == null ? "" : query.getViewType().trim().toUpperCase(java.util.Locale.ROOT);
        if ("TODO".equals(viewType)) {
            applyTodoFilter(wrapper, query);
        } else {
            if (StringUtils.hasText(query.getStatus())) {
                wrapper.eq(SysApprovalInstance::getStatus, query.getStatus());
            }
            if (query.getEmployeeId() != null) {
                wrapper.eq(SysApprovalInstance::getEmployeeId, query.getEmployeeId());
            }
            if (query.getDeptId() != null) {
                wrapper.eq(SysApprovalInstance::getEmployeeDeptId, query.getDeptId());
            }
            if ("MINE".equals(viewType)) {
                wrapper.eq(SysApprovalInstance::getApplicantId, CurrentUser.require().id());
            } else {
                applyVisibility(wrapper);
            }
        }
        wrapper.orderByDesc(SysApprovalInstance::getCreatedAt).orderByDesc(SysApprovalInstance::getId);
        Page<SysApprovalInstance> page = instanceMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public ApprovalInstanceView view(Long id) {
        SysApprovalInstance instance = require(id);
        assertVisible(instance);
        return toView(instance);
    }

    /** Returns the instance after enforcing approval visibility; used for approval-scoped attachments. */
    public SysApprovalInstance requireVisibleEntity(Long id) {
        SysApprovalInstance instance = require(id);
        assertVisible(instance);
        return instance;
    }

    private SysApprovalInstance requireForUpdate(Long id) {
        SysApprovalInstance instance = instanceMapper.selectOne(
                Wrappers.<SysApprovalInstance>lambdaQuery()
                        .eq(SysApprovalInstance::getId, id)
                        .last("limit 1 for update"));
        if (instance == null) {
            throw BizException.notFound("审批单不存在");
        }
        return instance;
    }

    /**
     * "待我审批": instances still PENDING with a PENDING task at the current step that
     * CurrentUser can act on right now. Not restricted by data scope (an approver must see
     * cross-department tasks assigned to their role).
     */
    private void applyTodoFilter(
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysApprovalInstance> wrapper,
            ApprovalQuery query) {
        LoginUser user = CurrentUser.require();
        List<String> roles = user.roles() == null ? List.of() : user.roles();
        boolean adminApprover = roles.contains("R_SUPER") || roles.contains("R_ADMIN");
        List<Object> params = new java.util.ArrayList<>();
        params.add(TenantContext.getOrDefault());
        String actorCondition;
        if (adminApprover) {
            actorCondition = "1 = 1";
        } else {
            String userParam = "{" + params.size() + "}";
            params.add(user.id());
            if (roles.isEmpty()) {
                actorCondition = "t.approver_id = " + userParam;
            } else {
                StringJoiner rolePh = new StringJoiner(",");
                for (String role : roles) {
                    rolePh.add("{" + params.size() + "}");
                    params.add(role);
                }
                actorCondition = "(t.approver_id = " + userParam
                        + " OR (t.approver_id IS NULL AND t.role_code IN (" + rolePh + ")))";
            }
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(SysApprovalInstance::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(SysApprovalInstance::getEmployeeDeptId, query.getDeptId());
        }
        wrapper.eq(SysApprovalInstance::getStatus, PENDING);
        wrapper.apply("EXISTS (SELECT 1 FROM sys_approval_task t WHERE t.tenant_id = {0}"
                + " AND t.instance_id = sys_approval_instance.id AND t.status = 'PENDING'"
                + " AND t.step_no = sys_approval_instance.current_step AND (" + actorCondition + "))",
                params.toArray());
    }

    private void applyVisibility(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysApprovalInstance> wrapper) {
        LoginUser user = CurrentUser.require();
        com.huagong.erp.platform.auth.security.DataScopeType scope = user.dataScope() == null
                ? com.huagong.erp.platform.auth.security.DataScopeType.SELF : user.dataScope();
        if (scope == com.huagong.erp.platform.auth.security.DataScopeType.ALL) {
            return;
        }
        String taskSubquery = taskSubquery(user);
        wrapper.and(w -> {
            dataScopeService.apply(w, SysApprovalInstance::getEmployeeDeptId,
                    SysApprovalInstance::getApplicantId);
            w.or().inSql(SysApprovalInstance::getId, taskSubquery);
        });
    }

    private void assertVisible(SysApprovalInstance instance) {
        LoginUser user = CurrentUser.require();
        if (java.util.Objects.equals(instance.getApplicantId(), user.id())) {
            return;
        }
        var taskQuery = Wrappers.<SysApprovalTask>lambdaQuery()
                .eq(SysApprovalTask::getInstanceId, instance.getId());
        if (user.roles() != null && !user.roles().isEmpty()) {
            taskQuery.and(w -> w.eq(SysApprovalTask::getApproverId, user.id())
                    .or().in(SysApprovalTask::getRoleCode, user.roles()));
        } else {
            taskQuery.eq(SysApprovalTask::getApproverId, user.id());
        }
        Long tasks = taskMapper.selectCount(taskQuery);
        if (tasks != null && tasks > 0) {
            return;
        }
        dataScopeService.assertCanAccess(instance.getEmployeeDeptId(), instance.getApplicantId());
    }

    private String taskSubquery(LoginUser user) {
        long tenant = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        StringBuilder sql = new StringBuilder("select distinct instance_id from sys_approval_task")
                .append(" where tenant_id = ").append(tenant)
                .append(" and (approver_id = ").append(user.id());
        if (user.roles() != null && !user.roles().isEmpty()) {
            sql.append(" or role_code in (");
            sql.append(user.roles().stream()
                    .map(role -> "'" + role.replace("'", "''") + "'")
                    .collect(java.util.stream.Collectors.joining(",")));
            sql.append(")");
        }
        sql.append(")");
        return sql.toString();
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
                        .last("limit 1 for update"));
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
        eventPublisher.publishEvent(new ApprovalFlowChangedEvent(instance.getId(),
                TenantContext.getOrDefault(), CANCELLED, null));
    }

    /** Lock the instance row FOR UPDATE and verify caller is the applicant with a still-pending request. */
    public SysApprovalInstance lockForWithdraw(Long id) {
        SysApprovalInstance instance = requireForUpdate(id);
        LoginUser user = CurrentUser.require();
        if (!Objects.equals(instance.getApplicantId(), user.id())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能撤回自己发起的审批");
        }
        if (!PENDING.equals(instance.getStatus())) {
            throw BizException.conflict("只有审批中的申请可以撤回");
        }
        return instance;
    }

    private void decide(Long id, boolean approved, String comment) {
        SysApprovalInstance instance = requireForUpdate(id);
        if (!PENDING.equals(instance.getStatus())) {
            throw BizException.conflict("审批已结束");
        }
        LoginUser user = CurrentUser.require();
        ConditionContext conditions = new ConditionContext(instance.getBizType(),
                instance.getBizNo(), instance.getAmount(), payloadFields(instance.getPayload()));
        List<SysApprovalFlowStep> applicable = steps(instance.getFlowId()).stream()
                .filter(step -> matches(step, conditions))
                .toList();
        int position = instance.getCurrentStep();
        if (position < 1 || position > applicable.size()) {
            throw BizException.conflict("审批步骤状态异常");
        }
        SysApprovalFlowStep currentStep = applicable.get(position - 1);
        SysApprovalTask task = pickTask(
                pendingTasksForUpdate(instance.getId(), currentStep.getStepNo()), user);
        if (task == null) {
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
            cancelPendingTasks(instance.getId());
            publish(instance, false, comment);
            eventPublisher.publishEvent(new ApprovalFlowChangedEvent(instance.getId(),
                    TenantContext.getOrDefault(), REJECTED, comment));
            return;
        }
        List<SysApprovalTask> remaining = pendingTasksForUpdate(
                instance.getId(), currentStep.getStepNo());
        Long approvedCount = taskMapper.selectCount(Wrappers.<SysApprovalTask>lambdaQuery()
                .eq(SysApprovalTask::getInstanceId, instance.getId())
                .eq(SysApprovalTask::getStepNo, currentStep.getStepNo())
                .eq(SysApprovalTask::getStatus, APPROVED));
        int required = task.getRequiredApprovals() == null ? 1 : task.getRequiredApprovals();
        if ((approvedCount == null ? 0 : approvedCount) < required) {
            return;
        }
        for (SysApprovalTask pending : remaining) {
            pending.setStatus(CANCELLED);
            pending.setActedAt(LocalDateTime.now());
            taskMapper.updateById(pending);
        }
        if (position < applicable.size()) {
            SysApprovalFlowStep next = applicable.get(position);
            instance.setCurrentStep(position + 1);
            instance.setTotalSteps(applicable.size());
            instanceMapper.updateById(instance);
            enterStep(instance, next);
            eventPublisher.publishEvent(new ApprovalFlowChangedEvent(instance.getId(),
                    TenantContext.getOrDefault(), PENDING, null));
            return;
        }
        instance.setStatus(APPROVED);
        instance.setCompletedAt(LocalDateTime.now());
        instanceMapper.updateById(instance);
        publish(instance, true, comment);
        eventPublisher.publishEvent(new ApprovalFlowChangedEvent(instance.getId(),
                TenantContext.getOrDefault(), APPROVED, comment));
    }

    /** Creates the tasks for one step: one per user for countersign, one role task for ANY. */
    private void enterStep(SysApprovalInstance instance, SysApprovalFlowStep step) {
        String mode = step.getApprovalMode() == null ? "ANY" : step.getApprovalMode().toUpperCase();
        if ("ALL".equals(mode) || "RATIO".equals(mode) || "COUNT".equals(mode)) {
            List<Long> users = eligibleUserIds(step.getRoleCode());
            if (users.isEmpty()) {
                log.warn("{} step {} of flow {} has no eligible users; falling back to a role task",
                        mode, step.getStepNo(), instance.getFlowId());
                createTask(instance.getId(), step.getStepNo(), step.getRoleCode(), "ANY", null, 1);
                return;
            }
            int required = requiredApprovals(step, users.size());
            for (Long userId : users) {
                createTask(instance.getId(), step.getStepNo(), step.getRoleCode(), mode,
                        userId, required);
            }
            return;
        }
        createTask(instance.getId(), step.getStepNo(), step.getRoleCode(), "ANY", null, 1);
    }

    private int requiredApprovals(SysApprovalFlowStep step, int total) {
        String mode = step.getApprovalMode() == null ? "ANY" : step.getApprovalMode().toUpperCase();
        return switch (mode) {
            case "ALL" -> total;
            case "RATIO" -> {
                BigDecimal ratio = step.getApprovalRatio() == null
                        ? BigDecimal.valueOf(100) : step.getApprovalRatio();
                int value = BigDecimal.valueOf(total).multiply(ratio)
                        .divide(BigDecimal.valueOf(100), 0, java.math.RoundingMode.CEILING)
                        .intValue();
                yield Math.max(1, Math.min(total, value));
            }
            case "COUNT" -> {
                int value = step.getApprovalCount() == null ? total : step.getApprovalCount();
                yield Math.max(1, Math.min(total, value));
            }
            default -> 1;
        };
    }

    private List<Long> eligibleUserIds(String roleCode) {
        return jdbc.queryForList("""
                SELECT DISTINCT u.id
                FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id = u.id AND ur.tenant_id = u.tenant_id
                JOIN sys_role r ON r.id = ur.role_id AND r.tenant_id = ur.tenant_id
                WHERE u.tenant_id = ? AND u.deleted_at IS NULL AND u.status = 1
                  AND r.deleted_at IS NULL AND r.code = ?
                ORDER BY u.id
                """, Long.class, TenantContext.getOrDefault(), roleCode);
    }

    /** Returns true when the current user is allowed to decide the given PENDING approval instance right now. */
    public boolean canActOn(Long instanceId) {
        if (instanceId == null) {
            return false;
        }
        LoginUser user = CurrentUser.get();
        if (user == null) {
            return false;
        }
        SysApprovalInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null || !PENDING.equals(instance.getStatus())) {
            return false;
        }
        List<SysApprovalTask> pending = taskMapper.selectList(Wrappers.<SysApprovalTask>lambdaQuery()
                .eq(SysApprovalTask::getInstanceId, instanceId)
                .eq(SysApprovalTask::getStepNo, instance.getCurrentStep())
                .eq(SysApprovalTask::getStatus, PENDING));
        return pickTask(pending, user) != null;
    }

    private SysApprovalTask pickTask(List<SysApprovalTask> pending, LoginUser user) {
        for (SysApprovalTask task : pending) {
            if (task.getApproverId() != null && task.getApproverId().equals(user.id())) {
                return task;
            }
        }
        boolean adminApprover = user.roles().contains("R_SUPER") || user.roles().contains("R_ADMIN");
        for (SysApprovalTask task : pending) {
            if (task.getApproverId() == null
                    && (adminApprover || user.roles().contains(task.getRoleCode()))) {
                return task;
            }
        }
        return adminApprover && !pending.isEmpty() ? pending.get(0) : null;
    }

    /**
     * Locking read: concurrent countersign decisions must serialize on the
     * step's pending tasks, otherwise two approvals can both observe a
     * remaining task and neither advances the instance.
     */
    private List<SysApprovalTask> pendingTasksForUpdate(Long instanceId, Integer stepNo) {
        return taskMapper.selectList(Wrappers.<SysApprovalTask>lambdaQuery()
                .eq(SysApprovalTask::getInstanceId, instanceId)
                .eq(SysApprovalTask::getStepNo, stepNo)
                .eq(SysApprovalTask::getStatus, PENDING)
                .orderByAsc(SysApprovalTask::getId)
                .last("FOR UPDATE"));
    }

    private void cancelPendingTasks(Long instanceId) {
        taskMapper.update(null, Wrappers.<SysApprovalTask>lambdaUpdate()
                .eq(SysApprovalTask::getInstanceId, instanceId)
                .eq(SysApprovalTask::getStatus, PENDING)
                .set(SysApprovalTask::getStatus, CANCELLED));
    }

    private boolean isAll(SysApprovalFlowStep step) {
        return "ALL".equalsIgnoreCase(step.getApprovalMode());
    }

    private void publish(SysApprovalInstance instance, boolean approved, String comment) {
        eventPublisher.publishEvent(new ApprovalDecidedEvent(instance.getBizType(), instance.getBizId(),
                approved, comment, instance.getPayload()));
    }

    private void createTask(Long instanceId, int stepNo, String roleCode,
                            String approvalMode, Long approverId, int requiredApprovals) {
        SysApprovalTask task = new SysApprovalTask();
        task.setInstanceId(instanceId);
        task.setStepNo(stepNo);
        task.setRoleCode(roleCode);
        task.setApprovalMode(approvalMode);
        task.setRequiredApprovals(requiredApprovals);
        task.setApproverId(approverId);
        task.setStatus(PENDING);
        taskMapper.insert(task);
    }

    private boolean matches(SysApprovalFlowStep step, ConditionContext context) {
        if (StringUtils.hasText(step.getConditionExpression())) {
            return evaluate(step.getConditionExpression(), context);
        }
        String operator = step.getConditionOperator();
        if (operator == null || operator.isBlank() || "ALWAYS".equalsIgnoreCase(operator)) {
            return true;
        }
        BigDecimal threshold = step.getConditionAmount();
        if (threshold == null) {
            return false;
        }
        int cmp = context.amount().compareTo(threshold);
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

    private boolean evaluate(String expression, ConditionContext context) {
        Map<String, String> values = new java.util.LinkedHashMap<>();
        values.put("amount", context.amount().stripTrailingZeros().toPlainString());
        values.put("biztype", context.bizType());
        values.put("bizno", context.bizNo());
        values.putAll(context.payload());
        return ApprovalConditionEvaluator.evaluate(expression, values);
    }

    private Map<String, String> payloadFields(String payload) {
        if (!StringUtils.hasText(payload)) {
            return Map.of();
        }
        try {
            JsonNode node = objectMapper.readTree(payload);
            if (node == null || !node.isObject()) {
                return Map.of();
            }
            Map<String, String> result = new java.util.LinkedHashMap<>();
            flatten("payload", node, result);
            return result;
        } catch (RuntimeException ex) {
            return Map.of();
        }
    }

    private void flatten(String prefix, JsonNode node, Map<String, String> result) {
        if (node == null) {
            return;
        }
        if (node.isValueNode()) {
            result.put(prefix.toLowerCase(), node.asText());
            return;
        }
        if (node.isObject()) {
            node.properties().forEach(entry -> flatten(
                    prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey(),
                    entry.getValue(), result));
        }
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
        LoginUser actor = CurrentUser.get();
        Long actorId = actor == null ? null : actor.id();
        Set<String> roles = actor == null ? Set.of() : Set.copyOf(actor.roles());
        boolean superUser = roles.contains("R_SUPER") || roles.contains("R_ADMIN");
        return instances.stream().map(instance -> {
            List<SysApprovalTask> instanceTasks = byInstance.getOrDefault(instance.getId(), List.of());
            SysUser applicant = instance.getApplicantId() == null ? null : users.get(instance.getApplicantId());
            List<ApprovalTaskView> taskViews = instanceTasks.stream()
                    .map(task -> new ApprovalTaskView(task.getId(), task.getStepNo(), task.getRoleCode(),
                            task.getApprovalMode(), task.getStatus(), task.getApproverId(),
                            task.getApproverId() == null || users.get(task.getApproverId()) == null ? null
                                    : displayName(users.get(task.getApproverId())),
                            task.getComment(), task.getActedAt()))
                    .toList();
            boolean canApprove = PENDING.equals(instance.getStatus())
                    && instanceTasks.stream()
                    .filter(task -> PENDING.equals(task.getStatus())
                            && Objects.equals(task.getStepNo(), instance.getCurrentStep()))
                    .anyMatch(task -> (actorId != null && actorId.equals(task.getApproverId()))
                            || (task.getApproverId() == null
                                && (superUser || roles.contains(task.getRoleCode())))
                            || (superUser && task.getApproverId() != null));
            boolean canWithdraw = PENDING.equals(instance.getStatus())
                    && Objects.equals(instance.getApplicantId(), actorId)
                    && WITHDRAWABLE_BIZ_TYPES.contains(instance.getBizType());
            return new ApprovalInstanceView(instance.getId(), instance.getBizType(), instance.getBizId(),
                    instance.getBizNo(), instance.getTitle(), instance.getAmount(), instance.getApplicantId(),
                    instance.getEmployeeName() != null ? instance.getEmployeeName()
                            : (applicant == null ? null : displayName(applicant)),
                    instance.getEmployeeNo(), instance.getStatus(),
                    instance.getCurrentStep(), instance.getTotalSteps(), instance.getCreatedAt(),
                    instance.getCompletedAt(), canApprove, taskViews, canWithdraw, instance.getPayload());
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

    private record ConditionContext(String bizType, String bizNo, BigDecimal amount,
                                    Map<String, String> payload) {
    }
}
