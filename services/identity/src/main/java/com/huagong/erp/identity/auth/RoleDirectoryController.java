package com.huagong.erp.identity.auth;

import com.huagong.erp.identity.tenant.InternalTokenGuard;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Internal directory used by the approval service to resolve countersign
 * assignees. Tenant comes from X-Tenant-Id; access requires the internal token.
 */
@RestController
@RequestMapping("/internal/identity/roles")
public class RoleDirectoryController {

    private final JdbcTemplate jdbc;
    private final InternalTokenGuard tokenGuard;

    public RoleDirectoryController(JdbcTemplate jdbc, InternalTokenGuard tokenGuard) {
        this.jdbc = jdbc;
        this.tokenGuard = tokenGuard;
    }

    @GetMapping("/{code}/members")
    public ResponseEntity<?> members(@PathVariable String code,
                                     @RequestHeader(value = "X-Internal-Token",
                                             required = false) String token,
                                     @RequestHeader(value = "X-Tenant-Id",
                                             required = false) Long tenantId) {
        if (!tokenGuard.isValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("code", "A0403", "msg", "invalid internal token"));
        }
        if (tenantId == null || tenantId <= 0) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("code", "A0403", "msg", "missing tenant context"));
        }
        List<Map<String, String>> roles = jdbc.query("""
                SELECT code, name FROM sys_role
                WHERE tenant_id = ? AND code = ? AND deleted_at IS NULL
                LIMIT 1
                """, (rs, rowNum) -> Map.of(
                "code", rs.getString("code"), "name", rs.getString("name")),
                tenantId, code);
        if (roles.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("code", "A0404", "msg", "role not found"));
        }
        List<Map<String, String>> members = jdbc.query("""
                SELECT DISTINCT u.id, COALESCE(NULLIF(u.real_name, ''), u.username) AS name
                FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id = u.id AND ur.tenant_id = u.tenant_id
                JOIN sys_role r ON r.id = ur.role_id AND r.tenant_id = ur.tenant_id
                WHERE u.tenant_id = ? AND u.status = 1 AND u.deleted_at IS NULL
                  AND r.deleted_at IS NULL AND r.code = ?
                ORDER BY u.id
                """, (rs, rowNum) -> Map.of(
                "id", String.valueOf(rs.getLong("id")),
                "name", rs.getString("name") == null ? "" : rs.getString("name")),
                tenantId, code);
        return ResponseEntity.ok(Map.of(
                "code", roles.get(0).get("code"),
                "name", roles.get(0).get("name"),
                "members", members));
    }
}
