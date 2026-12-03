package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.auth.IdGenerator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Initializes a freshly migrated tenant schema from the platform tenant (id 1)
 * on the control plane. Only tenant-scoped reference data is copied: departments,
 * posts, menus, roles, dictionaries, configuration, number rules, accounting
 * subjects and commission rules. The administrator is created from the
 * caller-supplied credentials; the platform's demo users are never copied.
 *
 * <p>Reads and writes use separate data sources; there is no cross-schema
 * JOIN, so the same code works for SHARED and SCHEMA isolation.</p>
 */
@Component
public class TenantDataSeeder {

    private static final long PLATFORM_TENANT_ID = 1L;

    private final JdbcTemplate controlPlane;
    private final IdGenerator idGenerator;
    private final PasswordEncoder passwordEncoder;

    public TenantDataSeeder(JdbcTemplate controlPlane, IdGenerator idGenerator,
                            PasswordEncoder passwordEncoder) {
        this.controlPlane = controlPlane;
        this.idGenerator = idGenerator;
        this.passwordEncoder = passwordEncoder;
    }

    public SeedSummary seed(long tenantId, String tenantName, JdbcTemplate tenant,
                            String adminUsername, String adminPassword) {
        Long companyId = createDefaultCompany(tenantId, tenantName, tenant);
        Map<Long, Long> deptMap = cloneDepts(tenantId, tenant);
        Map<Long, Long> postMap = clonePosts(tenantId, tenant);
        Map<Long, Long> menuMap = cloneMenus(tenantId, tenant);
        Map<Long, Long> roleMap = cloneRoles(tenantId, tenant);
        int roleMenus = cloneRoleMenus(tenantId, tenant, roleMap, menuMap);
        int roleDepts = cloneRoleDepts(tenantId, tenant, roleMap, deptMap);
        int dictTypes = cloneDictTypes(tenantId, tenant);
        int dictItems = cloneDictItems(tenantId, tenant);
        int configs = cloneConfigs(tenantId, tenant);
        int accounts = cloneAccounts(tenantId, tenant);
        int commissionRules = cloneCommissionRules(tenantId, tenant);
        int numberRules = cloneNumberRules(tenantId, tenant);
        createAdmin(tenantId, tenant, companyId, deptMap, postMap, roleMap,
                adminUsername, adminPassword);

        if (menuMap.isEmpty()) {
            throw new IllegalStateException("平台租户没有可复制的菜单");
        }
        if (roleMap.isEmpty()) {
            throw new IllegalStateException("平台租户没有可复制的角色");
        }
        if (numberRules == 0) {
            throw new IllegalStateException("平台租户没有编号规则");
        }
        return new SeedSummary(deptMap.size(), postMap.size(), menuMap.size(), roleMap.size(),
                roleMenus, roleDepts, dictTypes, dictItems, configs, accounts,
                commissionRules, numberRules);
    }

    private Long createDefaultCompany(long tenantId, String tenantName, JdbcTemplate tenant) {
        long id = idGenerator.next();
        tenant.update("""
                INSERT INTO sys_company
                    (id, tenant_id, code, name, sort, status, is_default, created_at, updated_at, version)
                VALUES (?, ?, 'default', ?, 0, 1, 1, NOW(3), NOW(3), 0)
                """, id, tenantId, tenantName);
        return id;
    }

    private Map<Long, Long> cloneDepts(long tenantId, JdbcTemplate tenant) {
        List<Map<String, Object>> rows = platformRows("sys_dept", "id");
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            idMap.put(id(row), idGenerator.next());
        }
        for (Map<String, Object> row : rows) {
            long parentId = longValue(row.get("parent_id"), 0L);
            tenant.update("""
                    INSERT INTO sys_dept (id, tenant_id, parent_id, name, code, leader, sort, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, idMap.get(id(row)), tenantId,
                    parentId == 0 ? 0L : idMap.getOrDefault(parentId, 0L),
                    row.get("name"), row.get("code"), row.get("leader"),
                    row.get("sort"), row.get("status"));
        }
        return idMap;
    }

    private Map<Long, Long> clonePosts(long tenantId, JdbcTemplate tenant) {
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : platformRows("sys_post", "id")) {
            long newId = idGenerator.next();
            idMap.put(id(row), newId);
            tenant.update("""
                    INSERT INTO sys_post (id, tenant_id, code, name, sort, status)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, newId, tenantId, row.get("code"), row.get("name"),
                    row.get("sort"), row.get("status"));
        }
        return idMap;
    }

    private Map<Long, Long> cloneMenus(long tenantId, JdbcTemplate tenant) {
        List<Map<String, Object>> rows = controlPlane.queryForList("""
                SELECT * FROM sys_menu
                WHERE tenant_id = ? AND COALESCE(platform_only, 0) = 0
                  AND deleted_at IS NULL
                ORDER BY id
                """, PLATFORM_TENANT_ID);
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            idMap.put(id(row), idGenerator.next());
        }
        for (Map<String, Object> row : rows) {
            long parentId = longValue(row.get("parent_id"), 0L);
            tenant.update("""
                    INSERT INTO sys_menu
                        (id, tenant_id, parent_id, route_name, title, type, path, component,
                         redirect, permission, icon, sort, visible, keep_alive, constant, status,
                         platform_managed)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                    """,
                    idMap.get(id(row)), tenantId,
                    parentId == 0 ? 0L : idMap.getOrDefault(parentId, 0L),
                    row.get("route_name"), row.get("title"), row.get("type"), row.get("path"),
                    row.get("component"), row.get("redirect"), row.get("permission"), row.get("icon"),
                    row.get("sort"), row.get("visible"), row.get("keep_alive"), row.get("constant"),
                    row.get("status"));
        }
        return idMap;
    }

    private Map<Long, Long> cloneRoles(long tenantId, JdbcTemplate tenant) {
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : platformRows("sys_role", "id")) {
            long newId = idGenerator.next();
            idMap.put(id(row), newId);
            tenant.update("""
                    INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, newId, tenantId, row.get("code"), row.get("name"), row.get("data_scope"),
                    row.get("sort"), row.get("status"), row.get("remark"));
        }
        return idMap;
    }

    private int cloneRoleMenus(long tenantId, JdbcTemplate tenant,
                               Map<Long, Long> roleMap, Map<Long, Long> menuMap) {
        int inserted = 0;
        for (Map<String, Object> row : controlPlane.queryForList(
                "SELECT role_id, menu_id FROM sys_role_menu WHERE tenant_id = ?", PLATFORM_TENANT_ID)) {
            Long roleId = roleMap.get(longValue(row.get("role_id"), -1L));
            Long menuId = menuMap.get(longValue(row.get("menu_id"), -1L));
            if (roleId == null || menuId == null) {
                continue;
            }
            tenant.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES (?, ?, ?)",
                    tenantId, roleId, menuId);
            inserted++;
        }
        return inserted;
    }

    private int cloneRoleDepts(long tenantId, JdbcTemplate tenant,
                               Map<Long, Long> roleMap, Map<Long, Long> deptMap) {
        int inserted = 0;
        for (Map<String, Object> row : controlPlane.queryForList(
                "SELECT role_id, dept_id FROM sys_role_dept WHERE tenant_id = ?", PLATFORM_TENANT_ID)) {
            Long roleId = roleMap.get(longValue(row.get("role_id"), -1L));
            Long deptId = deptMap.get(longValue(row.get("dept_id"), -1L));
            if (roleId == null || deptId == null) {
                continue;
            }
            tenant.update("INSERT INTO sys_role_dept (tenant_id, role_id, dept_id) VALUES (?, ?, ?)",
                    tenantId, roleId, deptId);
            inserted++;
        }
        return inserted;
    }

    private int cloneDictTypes(long tenantId, JdbcTemplate tenant) {
        int inserted = 0;
        for (Map<String, Object> row : platformRows("sys_dict_type", "id")) {
            tenant.update("""
                    INSERT INTO sys_dict_type (id, tenant_id, type, name, status, remark)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, idGenerator.next(), tenantId, row.get("type"), row.get("name"),
                    row.get("status"), row.get("remark"));
            inserted++;
        }
        return inserted;
    }

    private int cloneDictItems(long tenantId, JdbcTemplate tenant) {
        int inserted = 0;
        for (Map<String, Object> row : platformRows("sys_dict_item", "id")) {
            tenant.update("""
                    INSERT INTO sys_dict_item
                        (id, tenant_id, type, label, value, sort, color, status, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, idGenerator.next(), tenantId, row.get("type"), row.get("label"),
                    row.get("value"), row.get("sort"), row.get("color"), row.get("status"),
                    row.get("remark"));
            inserted++;
        }
        return inserted;
    }

    private int cloneConfigs(long tenantId, JdbcTemplate tenant) {
        int inserted = 0;
        for (Map<String, Object> row : platformRows("sys_config", "id")) {
            tenant.update("""
                    INSERT INTO sys_config (id, tenant_id, config_key, config_value, remark)
                    VALUES (?, ?, ?, ?, ?)
                    """, idGenerator.next(), tenantId, row.get("config_key"),
                    row.get("config_value"), row.get("remark"));
            inserted++;
        }
        return inserted;
    }

    private int cloneAccounts(long tenantId, JdbcTemplate tenant) {
        List<Map<String, Object>> rows = platformRows("fin_account", "id");
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            idMap.put(id(row), idGenerator.next());
        }
        for (Map<String, Object> row : rows) {
            Long parent = nullableId(row.get("parent_id"));
            tenant.update("""
                    INSERT INTO fin_account
                        (id, tenant_id, code, name, category, direction, parent_id, level, status, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, idMap.get(id(row)), tenantId, row.get("code"), row.get("name"),
                    row.get("category"), row.get("direction"),
                    parent == null ? null : idMap.get(parent),
                    row.get("level"), row.get("status"), row.get("remark"));
        }
        return rows.size();
    }

    private int cloneCommissionRules(long tenantId, JdbcTemplate tenant) {
        int inserted = 0;
        for (Map<String, Object> row : platformRows("fin_commission_rule", "id")) {
            tenant.update("""
                    INSERT INTO fin_commission_rule
                        (id, tenant_id, name, min_profit, max_profit, rate, status, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, idGenerator.next(), tenantId, row.get("name"), row.get("min_profit"),
                    row.get("max_profit"), row.get("rate"), row.get("status"), row.get("remark"));
            inserted++;
        }
        return inserted;
    }

    private int cloneNumberRules(long tenantId, JdbcTemplate tenant) {
        int inserted = 0;
        for (Map<String, Object> row : platformRows("sys_number_rule", "id")) {
            tenant.update("""
                    INSERT INTO sys_number_rule
                        (id, tenant_id, code, name, prefix, date_pattern, seq_length, reset_cycle,
                         current_seq, current_period, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, '', ?)
                    """, idGenerator.next(), tenantId, row.get("code"), row.get("name"),
                    row.get("prefix"), row.get("date_pattern"), row.get("seq_length"),
                    row.get("reset_cycle"), row.get("status"));
            inserted++;
        }
        return inserted;
    }

    private void createAdmin(long tenantId, JdbcTemplate tenant, long companyId,
                             Map<Long, Long> deptMap, Map<Long, Long> postMap,
                             Map<Long, Long> roleMap, String username, String password) {
        Long deptId = deptMap.values().stream().findFirst().orElse(null);
        Long postId = postMap.values().stream().findFirst().orElse(null);
        long userId = idGenerator.next();
        tenant.update("""
                INSERT INTO sys_user
                    (id, tenant_id, username, password_hash, real_name, dept_id, post_id, status)
                VALUES (?, ?, ?, ?, '租户管理员', ?, ?, 1)
                """, userId, tenantId, username, passwordEncoder.encode(password), deptId, postId);

        List<Long> superRoleIds = controlPlane.queryForList("""
                SELECT id FROM sys_role
                WHERE tenant_id = ? AND code = 'R_SUPER' AND deleted_at IS NULL
                LIMIT 1
                """, Long.class, PLATFORM_TENANT_ID);
        Long superRoleId = superRoleIds.isEmpty() ? null : superRoleIds.get(0);
        if (superRoleId == null) {
            throw new IllegalStateException("平台租户缺少 R_SUPER 角色");
        }
        Long mappedSuperRole = roleMap.get(superRoleId);
        if (mappedSuperRole == null) {
            throw new IllegalStateException("R_SUPER 角色未复制到租户");
        }
        tenant.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (?, ?, ?)",
                tenantId, userId, mappedSuperRole);
        tenant.update("INSERT INTO sys_user_company (tenant_id, user_id, company_id) VALUES (?, ?, ?)",
                tenantId, userId, companyId);
    }

    private List<Map<String, Object>> platformRows(String table, String orderColumn) {
        return controlPlane.queryForList(
                "SELECT * FROM " + table + " WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY "
                        + orderColumn,
                PLATFORM_TENANT_ID);
    }

    private static long id(Map<String, Object> row) {
        return ((Number) row.get("id")).longValue();
    }

    private static Long nullableId(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private static long longValue(Object value, long fallback) {
        return value instanceof Number number ? number.longValue() : fallback;
    }

    public record SeedSummary(
            int depts,
            int posts,
            int menus,
            int roles,
            int roleMenus,
            int roleDepts,
            int dictTypes,
            int dictItems,
            int configs,
            int accounts,
            int commissionRules,
            int numberRules
    ) {
    }
}
