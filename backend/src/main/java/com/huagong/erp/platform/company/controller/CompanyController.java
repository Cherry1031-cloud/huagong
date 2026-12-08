package com.huagong.erp.platform.company.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.company.dto.CompanyRequest;
import com.huagong.erp.platform.company.dto.CompanyView;
import com.huagong.erp.platform.company.service.CompanyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/system/companies")
@RequiredArgsConstructor
public class CompanyController {

    private final CompanyService companyService;

    /** Companies of the current workspace, used by the header selector. */
    @GetMapping("/my")
    public Result<List<CompanyView>> mine() {
        return Result.success(companyService.mine());
    }

    /** Current tenant's companies for the company-management page. */
    @GetMapping("/current")
    @RequiresPermission("system:company:query")
    public Result<List<CompanyView>> current() {
        return Result.success(companyService.currentTenant());
    }

    @GetMapping
    @RequiresPermission("system:tenant:query")
    public Result<List<CompanyView>> byTenant(@RequestParam Long tenantId) {
        return Result.success(companyService.byTenant(tenantId));
    }

    @PostMapping
    @RequiresPermission("system:company:create")
    @AuditLog(module = "company", action = "create")
    public Result<String> create(@Valid @RequestBody CompanyRequest request) {
        return Result.success(String.valueOf(companyService.create(request)));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:company:update")
    @AuditLog(module = "company", action = "update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody CompanyRequest request) {
        companyService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:company:delete")
    @AuditLog(module = "company", action = "delete")
    public Result<Void> delete(@PathVariable Long id) {
        companyService.delete(id);
        return Result.success();
    }
}
