package com.huagong.erp.platform.role.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.legacy.LegacyRbacWriteGuard;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.menu.dto.MenuNode;
import com.huagong.erp.platform.role.dto.DataScopeRequest;
import com.huagong.erp.platform.role.dto.IdsRequest;
import com.huagong.erp.platform.role.dto.RoleQuery;
import com.huagong.erp.platform.role.dto.RoleRequest;
import com.huagong.erp.platform.role.dto.RoleView;
import com.huagong.erp.platform.role.entity.SysRole;
import com.huagong.erp.platform.role.service.RoleService;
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
@RequestMapping("/api/v1/system/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;
    private final LegacyRbacWriteGuard rbacWriteGuard;

    @GetMapping
    @RequiresPermission("system:role:query")
    public Result<PageResult<SysRole>> page(@Valid RoleQuery query) {
        return Result.success(roleService.page(query));
    }

    @GetMapping("/all")
    @RequiresPermission("system:role:query")
    public Result<List<SysRole>> all() {
        return Result.success(roleService.all());
    }

    @GetMapping("/menu-tree")
    @RequiresPermission("system:role:query")
    public Result<List<MenuNode>> menuTree() {
        return Result.success(roleService.assignableMenuTree());
    }

    @GetMapping("/{id}")
    @RequiresPermission("system:role:query")
    public Result<RoleView> view(@PathVariable Long id) {
        return Result.success(roleService.view(id));
    }

    @PostMapping
    @AuditLog(module = "role", action = "create")
    @RequiresPermission("system:role:create")
    public Result<String> create(@Valid @RequestBody RoleRequest request) {
        rbacWriteGuard.requireWritable();
        return Result.success(String.valueOf(roleService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "role", action = "update")
    @RequiresPermission("system:role:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody RoleRequest request) {
        rbacWriteGuard.requireWritable();
        roleService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "role", action = "delete")
    @RequiresPermission("system:role:delete")
    public Result<Void> delete(@PathVariable Long id) {
        rbacWriteGuard.requireWritable();
        roleService.delete(id);
        return Result.success();
    }

    @PutMapping("/{id}/menus")
    @AuditLog(module = "role", action = "assign-menus")
    @RequiresPermission("system:role:update")
    public Result<Void> assignMenus(@PathVariable Long id, @Valid @RequestBody IdsRequest request) {
        rbacWriteGuard.requireWritable();
        roleService.assignMenus(id, request);
        return Result.success();
    }

    @PutMapping("/{id}/data-scope")
    @AuditLog(module = "role", action = "assign-data-scope")
    @RequiresPermission("system:role:update")
    public Result<Void> assignDataScope(@PathVariable Long id, @Valid @RequestBody DataScopeRequest request) {
        rbacWriteGuard.requireWritable();
        roleService.assignDataScope(id, request);
        return Result.success();
    }

    @PutMapping("/{id}/companies")
    @AuditLog(module = "role", action = "assign-companies")
    @RequiresPermission("system:role:update")
    public Result<Void> assignCompanies(@PathVariable Long id, @Valid @RequestBody IdsRequest request) {
        rbacWriteGuard.requireWritable();
        roleService.assignCompanies(id, request);
        return Result.success();
    }
}
