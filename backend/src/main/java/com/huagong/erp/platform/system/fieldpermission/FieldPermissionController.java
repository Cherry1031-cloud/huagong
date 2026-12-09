package com.huagong.erp.platform.system.fieldpermission;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/system/field-permissions")
@RequiredArgsConstructor
public class FieldPermissionController {

    private final JdbcTemplate jdbc;

    public record RuleRequest(
            @NotBlank String bizType,
            @NotBlank String fieldKey,
            Long roleId,
            Long userId,
            @NotBlank @Pattern(regexp = "VISIBLE|MASK|HIDE") String mode
    ) {
    }

    @GetMapping
    @RequiresPermission("system:field:permission")
    public Result<List<Map<String, Object>>> list(@RequestParam String bizType) {
        return Result.success(jdbc.queryForList("""
                SELECT id, biz_type, field_key, role_id, user_id, mode
                  FROM sys_field_permission
                 WHERE tenant_id = ? AND biz_type = ?
                 ORDER BY field_key
                """, com.huagong.erp.common.tenant.TenantContext.getOrDefault(),
                bizType.toUpperCase()));
    }

    @PostMapping
    @AuditLog(module = "field-permission", action = "upsert")
    @RequiresPermission("system:field:permission")
    public Result<Void> upsert(@Valid @RequestBody RuleRequest request) {
        if ((request.roleId() == null) == (request.userId() == null)) {
            throw com.huagong.erp.common.exception.BizException
                    .badRequest("角色和用户必须且只能指定一个");
        }
        long tenant = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        String bizType = request.bizType().toUpperCase();
        String field = request.fieldKey().toLowerCase();
        Long existing = request.userId() != null
                ? jdbc.query("SELECT id FROM sys_field_permission WHERE tenant_id=? AND biz_type=? AND field_key=? AND user_id=?",
                        rs -> rs.next() ? rs.getLong(1) : null, tenant, bizType, field, request.userId())
                : jdbc.query("SELECT id FROM sys_field_permission WHERE tenant_id=? AND biz_type=? AND field_key=? AND role_id=?",
                        rs -> rs.next() ? rs.getLong(1) : null, tenant, bizType, field, request.roleId());
        if (existing == null) {
            jdbc.update("""
                    INSERT INTO sys_field_permission
                        (id, tenant_id, biz_type, field_key, role_id, user_id, mode)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(), tenant,
                    bizType, field, request.roleId(), request.userId(), request.mode());
        } else {
            jdbc.update("UPDATE sys_field_permission SET mode = ? WHERE id = ?",
                    request.mode(), existing);
        }
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "field-permission", action = "delete")
    @RequiresPermission("system:field:permission")
    public Result<Void> delete(@PathVariable Long id) {
        jdbc.update("DELETE FROM sys_field_permission WHERE id = ? AND tenant_id = ?",
                id, com.huagong.erp.common.tenant.TenantContext.getOrDefault());
        return Result.success();
    }
}
