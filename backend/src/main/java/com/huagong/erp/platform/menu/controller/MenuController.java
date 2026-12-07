package com.huagong.erp.platform.menu.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.legacy.LegacyRbacWriteGuard;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.menu.dto.MenuNode;
import com.huagong.erp.platform.menu.dto.MenuRequest;
import com.huagong.erp.platform.menu.service.MenuService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/system/menus")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;
    private final LegacyRbacWriteGuard rbacWriteGuard;

    @GetMapping("/tree")
    @RequiresPermission("system:menu:query")
    public Result<List<MenuNode>> tree() {
        TenantAccess.requirePlatform();
        return Result.success(menuService.tree());
    }

    @PostMapping
    @AuditLog(module = "menu", action = "create")
    @RequiresPermission("system:menu:create")
    public Result<String> create(@Valid @RequestBody MenuRequest request) {
        rbacWriteGuard.requireWritable();
        TenantAccess.requirePlatform();
        return Result.success(String.valueOf(menuService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "menu", action = "update")
    @RequiresPermission("system:menu:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody MenuRequest request) {
        rbacWriteGuard.requireWritable();
        TenantAccess.requirePlatform();
        menuService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "menu", action = "delete")
    @RequiresPermission("system:menu:delete")
    public Result<Void> delete(@PathVariable Long id) {
        rbacWriteGuard.requireWritable();
        TenantAccess.requirePlatform();
        menuService.delete(id);
        return Result.success();
    }
}
