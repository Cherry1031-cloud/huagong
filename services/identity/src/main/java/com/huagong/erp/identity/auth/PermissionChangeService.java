package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Tenant-scoped permission change audit. */
@Service
public class PermissionChangeService {

    public static final String TEMPLATE_CREATED = "TEMPLATE_CREATED";
    public static final String TEMPLATE_UPDATED = "TEMPLATE_UPDATED";
    public static final String TEMPLATE_DELETED = "TEMPLATE_DELETED";
    public static final String TEMPLATE_APPLIED = "TEMPLATE_APPLIED";
    public static final String ROLE_CREATED = "ROLE_CREATED";
    public static final String ROLE_UPDATED = "ROLE_UPDATED";
    public static final String ROLE_DELETED = "ROLE_DELETED";
    public static final String ROLE_MENUS_ASSIGNED = "ROLE_MENUS_ASSIGNED";
    public static final String ROLE_DATA_SCOPE_ASSIGNED = "ROLE_DATA_SCOPE_ASSIGNED";
    public static final String ROLE_COMPANIES_ASSIGNED = "ROLE_COMPANIES_ASSIGNED";
    public static final String USER_ROLES_ASSIGNED = "USER_ROLES_ASSIGNED";

    private static final Logger log = LoggerFactory.getLogger(PermissionChangeService.class);

    private final IdentityTenantAccess tenants;
    private final IdGenerator ids;
    private final ObjectMapper json;

    public PermissionChangeService(IdentityTenantAccess tenants, IdGenerator ids,
                                   ObjectMapper json) {
        this.tenants = tenants;
        this.ids = ids;
        this.json = json;
    }

    public void record(long tenantId, String targetType, String targetId, Long actorId,
                       String action, Object before, Object after, String ip, String ua) {
        try {
            tenants.jdbc(tenantId).update("""
                    INSERT INTO sys_permission_change
                        (id, tenant_id, target_type, target_id, actor_id, action,
                         before_json, after_json, ip, ua, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), tenantId, targetType, targetId, actorId, action,
                    before == null ? null : json.writeValueAsString(before),
                    after == null ? null : json.writeValueAsString(after),
                    truncate(ip, 64), truncate(ua, 500), LocalDateTime.now());
        } catch (RuntimeException ex) {
            log.error("failed to write permission audit action={} target={}:{}: {}",
                    action, targetType, targetId, ex.getMessage());
        }
    }

    public PermissionChangePage list(long tenantId, String targetType, int page, int size) {
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int offset = (Math.max(page, 1) - 1) * safeSize;
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (StringUtils.hasText(targetType)) {
            where.append(" AND target_type = ?");
            args.add(targetType.trim().toUpperCase());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM sys_permission_change" + where,
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add(offset);
        List<PermissionChangeView> records = jdbc.query(
                "SELECT * FROM sys_permission_change" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> new PermissionChangeView(
                        String.valueOf(rs.getLong("id")), rs.getString("target_type"),
                        rs.getString("target_id"),
                        rs.getObject("actor_id") == null ? null
                                : String.valueOf(rs.getLong("actor_id")),
                        rs.getString("action"), rs.getString("before_json"),
                        rs.getString("after_json"), rs.getString("ip"), rs.getString("ua"),
                        rs.getObject("created_at", LocalDateTime.class)),
                pageArgs.toArray());
        return new PermissionChangePage(records, total == null ? 0 : total,
                Math.max(page, 1), safeSize);
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    public record PermissionChangeView(
            String id, String targetType, String targetId, String actorId, String action,
            String beforeJson, String afterJson, String ip, String ua,
            LocalDateTime createdAt
    ) {
    }

    public record PermissionChangePage(
            List<PermissionChangeView> records, long total, int current, int size
    ) {
    }
}
