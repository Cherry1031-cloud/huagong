package com.huagong.erp.platform.system.orgversion;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/system/org-versions")
@RequiredArgsConstructor
public class OrgVersionController {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public record PublishRequest(@NotBlank @Size(max = 100) String name) {
    }

    @GetMapping
    @RequiresPermission("system:org:version")
    public Result<List<Map<String, Object>>> list() {
        return Result.success(jdbc.queryForList("""
                SELECT id, version_no, name, operator_id, created_at
                  FROM sys_org_version WHERE tenant_id = ?
                 ORDER BY version_no DESC
                """, com.huagong.erp.common.tenant.TenantContext.getOrDefault()));
    }

    @GetMapping("/{id}")
    @RequiresPermission("system:org:version")
    public Result<Map<String, Object>> view(@PathVariable Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, version_no, name, snapshot, operator_id, created_at
                  FROM sys_org_version WHERE id = ? AND tenant_id = ?
                """, id, com.huagong.erp.common.tenant.TenantContext.getOrDefault());
        if (rows.isEmpty()) {
            throw BizException.notFound("组织架构版本不存在");
        }
        Map<String, Object> row = new java.util.LinkedHashMap<>(rows.get(0));
        try {
            row.put("snapshot", objectMapper.readTree(String.valueOf(row.get("snapshot"))));
        } catch (Exception ignored) {
            // keep raw snapshot if it cannot be parsed
        }
        return Result.success(row);
    }

    @PostMapping
    @AuditLog(module = "org-version", action = "publish")
    @RequiresPermission("system:org:version")
    @Transactional
    public Result<String> publish(@Valid @RequestBody PublishRequest request) {
        Long tenant = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(version_no), 0) FROM sys_org_version WHERE tenant_id = ?
                """, Integer.class, tenant);
        int next = (max == null ? 0 : max) + 1;
        List<Map<String, Object>> depts = jdbc.queryForList("""
                SELECT id, parent_id, name, code, sort, status
                  FROM sys_dept WHERE tenant_id = ? AND deleted_at IS NULL
                 ORDER BY sort, id
                """, tenant);
        String snapshot;
        try {
            snapshot = objectMapper.writeValueAsString(depts);
        } catch (Exception ex) {
            throw BizException.badRequest("组织架构快照生成失败");
        }
        Long id = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        jdbc.update("""
                INSERT INTO sys_org_version (id, tenant_id, version_no, name, snapshot, operator_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, tenant, next, request.name().trim(), snapshot,
                CurrentUser.get() == null ? null : CurrentUser.get().id());
        return Result.success(String.valueOf(id));
    }
}
