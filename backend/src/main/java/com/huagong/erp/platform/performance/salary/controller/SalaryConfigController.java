package com.huagong.erp.platform.performance.salary.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.performance.salary.dto.SalaryQuery;
import com.huagong.erp.platform.performance.salary.dto.SalaryRequest;
import com.huagong.erp.platform.performance.salary.dto.SalaryView;
import com.huagong.erp.platform.performance.salary.service.SalaryConfigService;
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
@RequestMapping("/api/v1/performance/salary-configs")
@RequiredArgsConstructor
public class SalaryConfigController {

    private final SalaryConfigService salaryService;

    @GetMapping
    @RequiresPermission("hr:salary:query")
    public Result<PageResult<SalaryView>> page(@Valid SalaryQuery query) {
        return Result.success(salaryService.page(query));
    }

    @GetMapping("/{id}/adjustments")
    @RequiresPermission("hr:salary:query")
    public Result<java.util.List<com.huagong.erp.platform.performance.salary.dto.SalaryAdjustmentView>> adjustments(
            @PathVariable Long id) {
        return Result.success(salaryService.adjustments(id));
    }

    @PostMapping
    @AuditLog(module = "salary_config", action = "create")
    @RequiresPermission("hr:salary:create")
    public Result<String> create(@Valid @RequestBody SalaryRequest request) {
        return Result.success(String.valueOf(salaryService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "salary_config", action = "update")
    @RequiresPermission("hr:salary:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SalaryRequest request) {
        salaryService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "salary_config", action = "delete")
    @RequiresPermission("hr:salary:delete")
    public Result<Void> delete(@PathVariable Long id) {
        salaryService.delete(id);
        return Result.success();
    }
}
