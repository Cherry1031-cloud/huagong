package com.huagong.erp.platform.user.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.auth.legacy.LegacyRbacWriteGuard;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.mfa.service.MfaService;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.user.dto.ResetPasswordRequest;
import com.huagong.erp.platform.user.dto.StatusRequest;
import com.huagong.erp.platform.user.dto.UserCreateRequest;
import com.huagong.erp.platform.user.dto.UserPermissionRequest;
import com.huagong.erp.platform.user.dto.UserPermissionView;
import com.huagong.erp.platform.user.dto.UserQuery;
import com.huagong.erp.platform.user.dto.UserUpdateRequest;
import com.huagong.erp.platform.user.dto.UserView;
import com.huagong.erp.platform.user.service.UserPermissionService;
import com.huagong.erp.platform.user.service.UserService;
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
@RequestMapping("/api/v1/system/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserPermissionService userPermissionService;
    private final MfaService mfaService;
    private final LegacyRbacWriteGuard rbacWriteGuard;

    @GetMapping
    @RequiresPermission("system:user:query")
    public Result<PageResult<UserView>> page(@Valid UserQuery query) {
        return Result.success(userService.page(query));
    }

    /** Lightweight user dropdown options; login required only (assignee / filter selectors). */
    @GetMapping("/options")
    public Result<List<com.huagong.erp.platform.user.dto.UserOption>> options() {
        return Result.success(userService.options());
    }

    @GetMapping("/{id}")
    @RequiresPermission("system:user:query")
    public Result<UserView> view(@PathVariable Long id) {
        return Result.success(userService.view(id));
    }

    @PostMapping
    @AuditLog(module = "user", action = "create")
    @RequiresPermission("system:user:create")
    public Result<String> create(@Valid @RequestBody UserCreateRequest request) {
        guardRoleAssignment(request.roleIds());
        return Result.success(String.valueOf(userService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "user", action = "update")
    @RequiresPermission("system:user:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        guardRoleAssignment(request.roleIds());
        userService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "user", action = "delete")
    @RequiresPermission("system:user:delete")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.success();
    }

    @PutMapping("/{id}/status")
    @AuditLog(module = "user", action = "status")
    @RequiresPermission("system:user:update")
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        userService.updateStatus(id, request.status());
        return Result.success();
    }

    @PutMapping("/{id}/password")
    @AuditLog(module = "user", action = "reset-password")
    @RequiresPermission("system:user:update")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}/mfa")
    @AuditLog(module = "user", action = "reset-mfa")
    @RequiresPermission("system:user:update")
    public Result<Void> resetMfa(@PathVariable Long id) {
        mfaService.reset(id);
        return Result.success();
    }

    private void guardRoleAssignment(java.util.List<Long> roleIds) {
        if (roleIds != null && !roleIds.isEmpty() && !rbacWriteGuard.enabled()) {
            throw new BizException(ErrorCode.FORBIDDEN,
                    "旧版用户角色分配已停用，请使用身份服务授权");
        }
    }

    @GetMapping("/{id}/roles")
    @RequiresPermission("system:user:query")
    public Result<List<Long>> roleIds(@PathVariable Long id) {
        return Result.success(userService.roleIds(id));
    }

    @GetMapping("/permission-catalog")
    @RequiresPermission("system:user:permission")
    public Result<List<String>> permissionCatalog() {
        return Result.success(userPermissionService.catalog());
    }

    @GetMapping("/{id}/permissions")
    @RequiresPermission("system:user:permission")
    public Result<UserPermissionView> permissions(@PathVariable Long id) {
        return Result.success(userPermissionService.view(id));
    }

    @PutMapping("/{id}/permissions")
    @AuditLog(module = "user", action = "permissions")
    @RequiresPermission("system:user:permission")
    public Result<Void> updatePermissions(@PathVariable Long id,
                                          @RequestBody UserPermissionRequest request) {
        userPermissionService.update(id, request);
        return Result.success();
    }
}
