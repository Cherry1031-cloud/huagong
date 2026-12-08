package com.huagong.erp.identity.auth;

import com.huagong.erp.identity.tenant.InternalTokenGuard;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Internal user directory used to render applicant/approver names in approval
 * views. Tenant comes from X-Tenant-Id; access requires the internal token.
 */
@RestController
@RequestMapping("/internal/identity/users")
public class UserDirectoryController {

    private static final int MAX_IDS = 200;

    private final JdbcTemplate jdbc;
    private final InternalTokenGuard tokenGuard;

    public UserDirectoryController(JdbcTemplate jdbc, InternalTokenGuard tokenGuard) {
        this.jdbc = jdbc;
        this.tokenGuard = tokenGuard;
    }

    @GetMapping
    public ResponseEntity<?> users(
            @RequestParam List<Long> ids,
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestHeader(value = "X-Tenant-Id", required = false) Long tenantId) {
        if (!tokenGuard.isValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("code", "A0403", "msg", "invalid internal token"));
        }
        if (tenantId == null || tenantId <= 0) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("code", "A0403", "msg", "missing tenant context"));
        }
        List<Long> distinct = ids == null ? List.of() : ids.stream()
                .filter(java.util.Objects::nonNull).distinct().limit(MAX_IDS).toList();
        if (distinct.isEmpty()) {
            return ResponseEntity.ok(Map.of("users", List.of()));
        }
        String placeholders = String.join(",",
                Collections.nCopies(distinct.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.addAll(distinct);
        String sql = "SELECT u.id, u.username,"
                + " COALESCE(NULLIF(u.real_name, ''), u.username) AS name"
                + " FROM sys_user u"
                + " WHERE u.tenant_id = ? AND u.deleted_at IS NULL"
                + " AND u.id IN (" + placeholders + ")"
                + " ORDER BY u.id";
        List<Map<String, String>> users = jdbc.query(sql, (rs, rowNum) -> Map.of(
                "id", String.valueOf(rs.getLong("id")),
                "username", rs.getString("username"),
                "name", rs.getString("name")), args.toArray());
        return ResponseEntity.ok(Map.of("users", users));
    }
}
