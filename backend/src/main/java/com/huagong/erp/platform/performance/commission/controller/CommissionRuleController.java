package com.huagong.erp.platform.performance.commission.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.performance.commission.dto.CommissionRuleRequest;
import com.huagong.erp.platform.performance.commission.entity.FinCommissionRule;
import com.huagong.erp.platform.performance.commission.service.CommissionRuleService;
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
@RequestMapping("/api/v1/performance/commission-rules")
@RequiredArgsConstructor
public class CommissionRuleController {

    private final CommissionRuleService ruleService;

    @GetMapping
    @RequiresPermission("fin:rule:query")
    public Result<PageResult<FinCommissionRule>> page(@Valid PageParam query) {
        return Result.success(ruleService.page(query));
    }

    @PostMapping
    @AuditLog(module = "commission_rule", action = "create")
    @RequiresPermission("fin:rule:create")
    public Result<String> create(@Valid @RequestBody CommissionRuleRequest request) {
        return Result.success(String.valueOf(ruleService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "commission_rule", action = "update")
    @RequiresPermission("fin:rule:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody CommissionRuleRequest request) {
        ruleService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "commission_rule", action = "delete")
    @RequiresPermission("fin:rule:delete")
    public Result<Void> delete(@PathVariable Long id) {
        ruleService.delete(id);
        return Result.success();
    }
}
