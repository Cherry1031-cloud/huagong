package com.huagong.erp.platform.approval.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.approval.dto.FlowRequest;
import com.huagong.erp.platform.approval.dto.FlowView;
import com.huagong.erp.platform.approval.service.ApprovalConditionEvaluator;
import com.huagong.erp.platform.approval.service.ApprovalFlowService;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/approval-flows")
@RequiredArgsConstructor
public class ApprovalFlowController {

    private final ApprovalFlowService flowService;

    @GetMapping
    @RequiresPermission("approval:flow:query")
    public Result<PageResult<FlowView>> page(@Valid PageParam query) {
        return Result.success(flowService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("approval:flow:query")
    public Result<FlowView> get(@PathVariable Long id) {
        return Result.success(flowService.get(id));
    }

    @PostMapping
    @AuditLog(module = "approval_flow", action = "create")
    @RequiresPermission("approval:flow:create")
    public Result<String> create(@Valid @RequestBody FlowRequest request) {
        return Result.success(String.valueOf(flowService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "approval_flow", action = "update")
    @RequiresPermission("approval:flow:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody FlowRequest request) {
        flowService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "approval_flow", action = "delete")
    @RequiresPermission("approval:flow:delete")
    public Result<Void> delete(@PathVariable Long id) {
        flowService.delete(id);
        return Result.success();
    }

    @PostMapping("/condition-test")
    @RequiresPermission("approval:flow:query")
    public Result<Boolean> testCondition(@RequestBody ConditionTestRequest request) {
        ApprovalConditionEvaluator.validate(request.expression());
        java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
        values.put("amount", request.amount() == null
                ? "0" : request.amount().stripTrailingZeros().toPlainString());
        values.put("biztype", request.bizType());
        values.put("bizno", request.bizNo());
        if (request.payload() != null) {
            request.payload().forEach((key, value) -> {
                String field = key.toLowerCase();
                values.put(field.startsWith("payload.") ? field : "payload." + field, value);
            });
        }
        return Result.success(ApprovalConditionEvaluator.evaluate(request.expression(), values));
    }

    public record ConditionTestRequest(String expression, String bizType, String bizNo,
                                       java.math.BigDecimal amount,
                                       java.util.Map<String, String> payload) {
    }
}
