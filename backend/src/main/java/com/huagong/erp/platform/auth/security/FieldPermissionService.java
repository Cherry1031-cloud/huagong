package com.huagong.erp.platform.auth.security;

import com.huagong.erp.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves field visibility for the current user. User overrides win over role
 * rules; fields without a rule are handled by the caller's default policy.
 */
@Service
@RequiredArgsConstructor
public class FieldPermissionService {

    public static final String VISIBLE = "VISIBLE";
    public static final String MASK = "MASK";
    public static final String HIDE = "HIDE";

    private final JdbcTemplate jdbc;

    public Map<String, String> modes(String bizType) {
        LoginUser user = CurrentUser.get();
        if (user == null) {
            return Map.of();
        }
        long tenant = TenantContext.getOrDefault();
        Map<String, String> result = new HashMap<>();
        List<Long> roleIds = jdbc.queryForList("""
                SELECT role_id FROM sys_user_role WHERE tenant_id = ? AND user_id = ?
                """, Long.class, tenant, user.id());
        if (!roleIds.isEmpty()) {
            String placeholders = String.join(",", roleIds.stream().map(id -> "?").toList());
            Object[] args = new Object[roleIds.size() + 2];
            args[0] = tenant;
            args[1] = bizType;
            for (int i = 0; i < roleIds.size(); i++) {
                args[i + 2] = roleIds.get(i);
            }
            jdbc.query("""
                    SELECT field_key, mode FROM sys_field_permission
                     WHERE tenant_id = ? AND biz_type = ? AND user_id IS NULL
                       AND role_id IN (%s)
                    """.formatted(placeholders), rs -> {
                result.put(rs.getString("field_key").toLowerCase(Locale.ROOT),
                        rs.getString("mode"));
            }, args);
        }
        jdbc.query("""
                SELECT field_key, mode FROM sys_field_permission
                 WHERE tenant_id = ? AND biz_type = ? AND user_id = ?
                """, rs -> {
            result.put(rs.getString("field_key").toLowerCase(Locale.ROOT),
                    rs.getString("mode"));
        }, tenant, bizType, user.id());
        return result;
    }

    public String mode(Map<String, String> modes, String field) {
        return modes.getOrDefault(field.toLowerCase(Locale.ROOT), VISIBLE);
    }
}
