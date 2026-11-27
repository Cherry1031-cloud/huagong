package com.huagong.erp.platform.openapi.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.openapi.dto.ApiKeyCreatedView;
import com.huagong.erp.platform.openapi.dto.ApiKeyRequest;
import com.huagong.erp.platform.openapi.dto.ApiKeyView;
import com.huagong.erp.platform.openapi.service.ApiKeyService;
import com.huagong.erp.platform.tenant.service.TenantAccess;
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
@RequestMapping("/api/v1/system/api-keys")
@RequiredArgsConstructor
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    @GetMapping
    @RequiresPermission("system:openapi:query")
    public Result<PageResult<ApiKeyView>> page(@Valid PageParam query) {
        TenantAccess.requirePlatform();
        return Result.success(apiKeyService.page(query));
    }

    @PostMapping
    @AuditLog(module = "api_key", action = "create")
    @RequiresPermission("system:openapi:create")
    public Result<ApiKeyCreatedView> create(@Valid @RequestBody ApiKeyRequest request) {
        TenantAccess.requirePlatform();
        return Result.success(apiKeyService.create(request));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "api_key", action = "update")
    @RequiresPermission("system:openapi:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ApiKeyRequest request) {
        TenantAccess.requirePlatform();
        apiKeyService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "api_key", action = "delete")
    @RequiresPermission("system:openapi:delete")
    public Result<Void> delete(@PathVariable Long id) {
        TenantAccess.requirePlatform();
        apiKeyService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/rotate")
    @AuditLog(module = "api_key", action = "rotate")
    @RequiresPermission("system:openapi:rotate")
    public Result<ApiKeyCreatedView> rotate(@PathVariable Long id) {
        TenantAccess.requirePlatform();
        return Result.success(apiKeyService.rotate(id));
    }
}
