package com.huagong.erp.platform.tenant.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.tenant.dto.TenantRequest;
import com.huagong.erp.platform.tenant.dto.TenantView;
import com.huagong.erp.platform.tenant.service.TenantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system/tenants")
@RequiredArgsConstructor
public class TenantController {

    private final TenantService tenantService;

    @GetMapping
    @RequiresPermission("system:tenant:query")
    public Result<PageResult<TenantView>> page(@Valid PageParam query) {
        return Result.success(tenantService.page(query));
    }

    @PostMapping
    @AuditLog(module = "tenant", action = "create")
    @RequiresPermission("system:tenant:create")
    public Result<String> create(@Valid @RequestBody TenantRequest request) {
        return Result.success(String.valueOf(tenantService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "tenant", action = "update")
    @RequiresPermission("system:tenant:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody TenantRequest request) {
        tenantService.update(id, request);
        return Result.success();
    }
}
