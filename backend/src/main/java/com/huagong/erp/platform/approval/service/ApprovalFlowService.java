package com.huagong.erp.platform.approval.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.approval.dto.FlowRequest;
import com.huagong.erp.platform.approval.dto.FlowStepRequest;
import com.huagong.erp.platform.approval.dto.FlowStepView;
import com.huagong.erp.platform.approval.dto.FlowView;
import com.huagong.erp.platform.approval.entity.SysApprovalFlow;
import com.huagong.erp.platform.approval.entity.SysApprovalFlowStep;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowStepMapper;
import com.huagong.erp.platform.role.entity.SysRole;
import com.huagong.erp.platform.role.mapper.SysRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApprovalFlowService {

    private static final Set<String> BIZ_TYPES = Set.of(
            "PURCHASE_ORDER", "PAYABLE_PAYMENT", "RECEIVABLE_RECEIVE", "CONTRACT_DISCOUNT",
            "EXPENSE_REIMBURSEMENT");
    private static final Set<String> CONDITION_OPERATORS = Set.of(
            "ALWAYS", "GT", "GTE", "LT", "LTE", "EQ", "NE");
    private static final Set<String> APPROVAL_MODES = Set.of("ANY", "ALL");

    private final SysApprovalFlowMapper flowMapper;
    private final SysApprovalFlowStepMapper stepMapper;
    private final SysRoleMapper roleMapper;

    public PageResult<FlowView> page(PageParam query) {
        var wrapper = Wrappers.<SysApprovalFlow>lambdaQuery().orderByDesc(SysApprovalFlow::getCreatedAt);
        Page<SysApprovalFlow> page = flowMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public FlowView get(Long id) {
        return toView(require(id));
    }

    @Transactional
    public Long create(FlowRequest request) {
        validate(request);
        SysApprovalFlow flow = new SysApprovalFlow();
        apply(flow, request);
        flowMapper.insert(flow);
        saveSteps(flow.getId(), request.steps());
        return flow.getId();
    }

    @Transactional
    public void update(Long id, FlowRequest request) {
        SysApprovalFlow flow = require(id);
        validate(request);
        apply(flow, request);
        flowMapper.updateById(flow);
        stepMapper.delete(Wrappers.<SysApprovalFlowStep>lambdaQuery()
                .eq(SysApprovalFlowStep::getFlowId, id));
        saveSteps(id, request.steps());
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        flowMapper.deleteById(id);
        stepMapper.delete(Wrappers.<SysApprovalFlowStep>lambdaQuery()
                .eq(SysApprovalFlowStep::getFlowId, id));
    }

    private void validate(FlowRequest request) {
        if (!BIZ_TYPES.contains(request.bizType())) {
            throw BizException.badRequest("不支持的业务类型");
        }
        for (FlowStepRequest step : request.steps()) {
            Long count = roleMapper.selectCount(Wrappers.<SysRole>lambdaQuery()
                    .eq(SysRole::getCode, step.roleCode()));
            if (count == null || count == 0) {
                throw BizException.badRequest("审批角色不存在：" + step.roleCode());
            }
            String mode = normalizeMode(step.approvalMode());
            if (!APPROVAL_MODES.contains(mode)) {
                throw BizException.badRequest("不支持的审批方式：" + step.approvalMode());
            }
            String operator = normalizeOperator(step.conditionOperator());
            if (!CONDITION_OPERATORS.contains(operator)) {
                throw BizException.badRequest("不支持的条件运算符：" + step.conditionOperator());
            }
            if (!"ALWAYS".equals(operator) && step.conditionAmount() == null
                    && !StringUtils.hasText(step.conditionExpression())) {
                throw BizException.badRequest("条件金额不能为空：" + step.roleCode());
            }
            if (StringUtils.hasText(step.conditionExpression())) {
                validateExpression(step.conditionExpression());
            }
        }
    }

    private SysApprovalFlow require(Long id) {
        SysApprovalFlow flow = flowMapper.selectById(id);
        if (flow == null) {
            throw BizException.notFound("审批流程不存在");
        }
        return flow;
    }

    private void apply(SysApprovalFlow flow, FlowRequest request) {
        flow.setBizType(request.bizType());
        flow.setName(request.name());
        flow.setMinAmount(request.minAmount() == null ? BigDecimal.ZERO : request.minAmount());
        flow.setEnabled(request.enabled() == null ? 1 : request.enabled());
        flow.setRemark(request.remark());
    }

    private void saveSteps(Long flowId, List<FlowStepRequest> steps) {
        int stepNo = 1;
        for (FlowStepRequest request : steps) {
            SysApprovalFlowStep step = new SysApprovalFlowStep();
            step.setFlowId(flowId);
            step.setStepNo(stepNo++);
            step.setRoleCode(request.roleCode());
            step.setApprovalMode(normalizeMode(request.approvalMode()));
            step.setConditionOperator(normalizeOperator(request.conditionOperator()));
            step.setConditionAmount(request.conditionAmount());
            step.setConditionExpression(StringUtils.hasText(request.conditionExpression())
                    ? request.conditionExpression().trim() : null);
            stepMapper.insert(step);
        }
    }

    private List<FlowView> toViews(List<SysApprovalFlow> flows) {
        if (flows.isEmpty()) {
            return List.of();
        }
        Set<Long> flowIds = flows.stream().map(SysApprovalFlow::getId).collect(Collectors.toSet());
        List<SysApprovalFlowStep> steps = stepMapper.selectList(Wrappers.<SysApprovalFlowStep>lambdaQuery()
                .in(SysApprovalFlowStep::getFlowId, flowIds)
                .orderByAsc(SysApprovalFlowStep::getStepNo));
        Map<Long, List<SysApprovalFlowStep>> byFlow = steps.stream()
                .collect(Collectors.groupingBy(SysApprovalFlowStep::getFlowId));
        Map<String, String> roleNames = roleNames(steps.stream().map(SysApprovalFlowStep::getRoleCode).toList());
        return flows.stream().map(flow -> {
            List<FlowStepView> views = new ArrayList<>();
            for (SysApprovalFlowStep step : byFlow.getOrDefault(flow.getId(), List.of())) {
                views.add(new FlowStepView(step.getId(), step.getStepNo(), step.getRoleCode(),
                        roleNames.get(step.getRoleCode()), step.getApprovalMode(),
                        step.getConditionOperator(), step.getConditionAmount(),
                        step.getConditionExpression()));
            }
            return new FlowView(flow.getId(), flow.getBizType(), flow.getName(), flow.getMinAmount(),
                    flow.getEnabled(), flow.getRemark(), flow.getCreatedAt(), views);
        }).toList();
    }

    private FlowView toView(SysApprovalFlow flow) {
        List<SysApprovalFlowStep> steps = stepMapper.selectList(Wrappers.<SysApprovalFlowStep>lambdaQuery()
                .eq(SysApprovalFlowStep::getFlowId, flow.getId())
                .orderByAsc(SysApprovalFlowStep::getStepNo));
        Map<String, String> roleNames = roleNames(steps.stream().map(SysApprovalFlowStep::getRoleCode).toList());
        List<FlowStepView> views = steps.stream()
                .map(step -> new FlowStepView(step.getId(), step.getStepNo(), step.getRoleCode(),
                        roleNames.get(step.getRoleCode()), step.getApprovalMode(),
                        step.getConditionOperator(), step.getConditionAmount(),
                        step.getConditionExpression()))
                .toList();
        return new FlowView(flow.getId(), flow.getBizType(), flow.getName(), flow.getMinAmount(),
                flow.getEnabled(), flow.getRemark(), flow.getCreatedAt(), views);
    }

    static final java.util.regex.Pattern EXPRESSION = java.util.regex.Pattern.compile(
            "\\s*([A-Za-z][A-Za-z0-9_.-]{0,80})\\s*(>=|<=|!=|==|=|>|<|contains)\\s*(.+?)\\s*",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    private void validateExpression(String expression) {
        var matcher = EXPRESSION.matcher(expression);
        if (!matcher.matches()) {
            throw BizException.badRequest("条件表达式格式不正确");
        }
        String field = matcher.group(1);
        if (!"amount".equals(field) && !"bizType".equals(field) && !"bizNo".equals(field)
                && !field.matches("payload\\.[A-Za-z][A-Za-z0-9_]{0,49}")) {
            throw BizException.badRequest("不支持的条件字段：" + field);
        }
        String value = matcher.group(3).trim();
        if (value.isEmpty()) {
            throw BizException.badRequest("条件值不能为空");
        }
        if ("amount".equals(field)) {
            try {
                new BigDecimal(value.replace("\"", "").replace("'", ""));
            } catch (NumberFormatException ex) {
                throw BizException.badRequest("金额条件值必须是数字");
            }
        }
    }

    private String normalizeOperator(String operator) {
        return operator == null || operator.isBlank() ? "ALWAYS" : operator.trim().toUpperCase();
    }

    private String normalizeMode(String mode) {
        return mode == null || mode.isBlank() ? "ANY" : mode.trim().toUpperCase();
    }

    private Map<String, String> roleNames(List<String> roleCodes) {
        Set<String> codes = roleCodes.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (codes.isEmpty()) {
            return Map.of();
        }
        return roleMapper.selectList(Wrappers.<SysRole>lambdaQuery().in(SysRole::getCode, codes))
                .stream().collect(Collectors.toMap(SysRole::getCode, SysRole::getName));
    }
}
