package com.huagong.erp.platform.role.template.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.ApplyRequest;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.ApplyResult;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.ChangeView;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.Payload;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.View;
import com.huagong.erp.platform.role.template.service.PermissionTemplateService;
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
@RequestMapping("/api/v1/system")
@RequiredArgsConstructor
public class PermissionTemplateController {

    private static final String MANAGE = "system:permission-template:manage";

    private final PermissionTemplateService service;

    @GetMapping("/permission-templates")
    @RequiresPermission(MANAGE)
    public Result<List<View>> list(@RequestParam(required = false) Long tenantId,
                                   @RequestParam(required = false) String keyword,
                                   @RequestParam(required = false) Integer status) {
        return Result.success(service.list(tenantId, keyword, status));
    }

    @GetMapping("/permission-templates/{id}")
    @RequiresPermission(MANAGE)
    public Result<View> view(@PathVariable Long id, @RequestParam(required = false) Long tenantId) {
        return Result.success(service.view(id, tenantId));
    }

    @PostMapping("/permission-templates")
    @AuditLog(module = "permission_template", action = "create")
    @RequiresPermission(MANAGE)
    public Result<String> create(@Valid @RequestBody Payload payload,
                                 @RequestParam(required = false) Long tenantId) {
        return Result.success(service.create(payload, tenantId));
    }

    @PutMapping("/permission-templates/{id}")
    @AuditLog(module = "permission_template", action = "update")
    @RequiresPermission(MANAGE)
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody Payload payload,
                               @RequestParam(required = false) Long tenantId) {
        service.update(id, payload, tenantId);
        return Result.success();
    }

    @DeleteMapping("/permission-templates/{id}")
    @AuditLog(module = "permission_template", action = "delete")
    @RequiresPermission(MANAGE)
    public Result<Void> delete(@PathVariable Long id, @RequestParam(required = false) Long tenantId) {
        service.delete(id, tenantId);
        return Result.success();
    }

    @PostMapping("/permission-templates/{id}/apply")
    @AuditLog(module = "permission_template", action = "apply")
    @RequiresPermission(MANAGE)
    public Result<ApplyResult> apply(@PathVariable Long id, @RequestBody ApplyRequest request,
                                     @RequestParam(required = false) Long tenantId) {
        return Result.success(service.apply(id, request.roleId(), tenantId));
    }

    @GetMapping("/permission-changes")
    @RequiresPermission(MANAGE)
    public Result<PageResult<ChangeView>> changes(@RequestParam(required = false) Long tenantId,
                                                  @RequestParam(required = false) String targetType,
                                                  @RequestParam(required = false) Long page,
                                                  @RequestParam(required = false) Long current,
                                                  @RequestParam(defaultValue = "20") long size) {
        long cur = page != null ? page : (current != null ? current : 1L);
        return Result.success(service.changes(tenantId, targetType, cur, size));
    }
}
