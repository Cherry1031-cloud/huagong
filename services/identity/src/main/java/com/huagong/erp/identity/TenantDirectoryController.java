package com.huagong.erp.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/internal/tenants")
public class TenantDirectoryController {

    private final JdbcTemplate jdbc;
    private final String internalToken;

    public TenantDirectoryController(JdbcTemplate jdbc,
                                     @Value("${identity.internal-token}") String internalToken) {
        this.jdbc = jdbc;
        this.internalToken = internalToken;
    }

    @GetMapping("/{code}")
    public ResponseEntity<?> byCode(@PathVariable String code,
                                    @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!internalToken.equals(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("code", "A0403", "msg", "invalid internal token"));
        }
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, code, name, status, isolation_mode, db_name, db_secret_ref, expire_at
                FROM sys_tenant
                WHERE code = ? AND deleted_at IS NULL
                LIMIT 1
                """, code);
        if (rows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("code", "A0404", "msg", "tenant not found"));
        }
        Map<String, Object> row = rows.get(0);
        Object expire = row.get("expire_at");
        LocalDate expireAt = expire instanceof LocalDate date ? date
                : expire instanceof java.sql.Date date ? date.toLocalDate() : null;
        TenantDirectoryView view = new TenantDirectoryView(
                String.valueOf(row.get("id")),
                String.valueOf(row.get("code")),
                String.valueOf(row.get("name")),
                row.get("status") == null ? 0 : ((Number) row.get("status")).intValue(),
                String.valueOf(row.get("isolation_mode")),
                row.get("db_name") == null ? null : String.valueOf(row.get("db_name")),
                row.get("db_secret_ref") == null ? null : String.valueOf(row.get("db_secret_ref")),
                expireAt
        );
        return ResponseEntity.ok(view);
    }

    public record TenantDirectoryView(
            String id,
            String code,
            String name,
            int status,
            String isolationMode,
            String dbName,
            String dbSecretRef,
            LocalDate expireAt
    ) {
    }
}
