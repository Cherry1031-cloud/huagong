package com.huagong.erp.platform.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.platform.tenant.dto.TenantSyncResult;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 将平台新增的菜单、角色授权、会计科目、字典、参数与编号规则同步到存量租户。
 * 只新增缺失项，不修改或删除租户已有的自定义配置。
 */
@Service
@RequiredArgsConstructor
public class TenantUpgradeService {

    private static final long PLATFORM = 1L;

    private final JdbcTemplate jdbc;

    @Transactional
    public TenantSyncResult sync(Long tenantId) {
        return sync(tenantId, false);
    }

    /**
     * @param full when true, overwrite platform-managed menu fields and disable
     *             menus removed from the platform. Tenant custom menus untouched.
     */
    @Transactional
    public TenantSyncResult sync(Long tenantId, boolean full) {
        TenantAccess.requirePlatform();
        if (tenantId == null || tenantId == PLATFORM) {
            throw com.huagong.erp.common.exception.BizException.badRequest("不能同步平台租户");
        }
        MenuSync menus = syncMenus(tenantId, full);
        int roleMenus = syncRoleMenus(tenantId);
        int accounts = syncAccounts(tenantId);
        int dictTypes = syncDictTypes(tenantId);
        int dictItems = syncDictItems(tenantId);
        int configs = syncConfigs(tenantId);
        int numberRules = syncNumberRules(tenantId);
        return new TenantSyncResult(menus.added(), menus.updated(), menus.disabled(),
                roleMenus, accounts, dictTypes, dictItems, configs, numberRules);
    }

    @Transactional
    public TenantSyncResult syncAll() {
        return syncAll(false);
    }

    @Transactional
    public TenantSyncResult syncAll(boolean full) {
        TenantAccess.requirePlatform();
        TenantSyncResult total = new TenantSyncResult(0, 0, 0, 0, 0, 0, 0, 0, 0);
        List<Long> tenantIds = jdbc.queryForList(
                "SELECT id FROM sys_tenant WHERE id <> ? ORDER BY id", Long.class, PLATFORM);
        for (Long tenantId : tenantIds) {
            total = total.plus(sync(tenantId, full));
        }
        return total;
    }

    private MenuSync syncMenus(Long tenantId, boolean full) {
        List<Map<String, Object>> platformMenus = jdbc.queryForList(
                "SELECT * FROM sys_menu WHERE tenant_id = ? ORDER BY id", PLATFORM);
        Map<String, Long> existing = new HashMap<>();
        Map<Long, Boolean> managed = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT id, route_name, type, path, permission, platform_managed FROM sys_menu WHERE tenant_id = ?",
                tenantId)) {
            Long id = ((Number) row.get("id")).longValue();
            existing.put(menuKey(row), id);
            managed.put(id, Integer.valueOf(1).equals(((Number) row.get("platform_managed")).intValue()));
        }
        Map<Long, Long> platformToTenant = new LinkedHashMap<>();
        int added = 0;
        int updated = 0;
        for (Map<String, Object> row : platformMenus) {
            if (Integer.valueOf(1).equals(((Number) row.get("platform_only")).intValue())) {
                continue;
            }
            Long platformId = ((Number) row.get("id")).longValue();
            String key = menuKey(row);
            Long tenantMenuId = existing.get(key);
            Long parent = row.get("parent_id") == null ? 0L : ((Number) row.get("parent_id")).longValue();
            Long tenantParent = parent == 0 ? 0L : platformToTenant.getOrDefault(parent, 0L);
            if (tenantMenuId == null) {
                tenantMenuId = IdWorker.getId();
                jdbc.update("INSERT INTO sys_menu (id, tenant_id, parent_id, route_name, title, type, path, "
                                + "component, redirect, permission, icon, sort, visible, keep_alive, constant, status, "
                                + "platform_managed) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                        tenantMenuId, tenantId, tenantParent,
                        row.get("route_name"), row.get("title"), row.get("type"), row.get("path"),
                        row.get("component"), row.get("redirect"), row.get("permission"), row.get("icon"),
                        row.get("sort"), row.get("visible"), row.get("keep_alive"), row.get("constant"),
                        row.get("status"), 1);
                existing.put(key, tenantMenuId);
                managed.put(tenantMenuId, true);
                added++;
            } else if (full && Boolean.TRUE.equals(managed.get(tenantMenuId))) {
                jdbc.update("UPDATE sys_menu SET parent_id = ?, title = ?, type = ?, path = ?, component = ?, "
                                + "redirect = ?, permission = ?, icon = ?, sort = ?, visible = ?, keep_alive = ?, "
                                + "constant = ?, status = ? WHERE id = ? AND tenant_id = ?",
                        tenantParent, row.get("title"), row.get("type"), row.get("path"),
                        row.get("component"), row.get("redirect"), row.get("permission"), row.get("icon"),
                        row.get("sort"), row.get("visible"), row.get("keep_alive"), row.get("constant"),
                        row.get("status"), tenantMenuId, tenantId);
                updated++;
            }
            platformToTenant.put(platformId, tenantMenuId);
        }

        int disabled = 0;
        if (full) {
            java.util.Set<String> platformKeys = new java.util.HashSet<>();
            platformMenus.forEach(row -> platformKeys.add(menuKey(row)));
            for (Map.Entry<String, Long> entry : existing.entrySet()) {
                if (!platformKeys.contains(entry.getKey()) && Boolean.TRUE.equals(managed.get(entry.getValue()))) {
                    disabled += jdbc.update(
                            "UPDATE sys_menu SET status = 0 WHERE id = ? AND tenant_id = ? AND status = 1",
                            entry.getValue(), tenantId);
                }
            }
        }
        return new MenuSync(added, updated, disabled);
    }

    private record MenuSync(int added, int updated, int disabled) {
    }

    private int syncRoleMenus(Long tenantId) {
        Map<String, Long> tenantRoles = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT id, code FROM sys_role WHERE tenant_id = ?", tenantId)) {
            tenantRoles.put(String.valueOf(row.get("code")), ((Number) row.get("id")).longValue());
        }
        Map<Long, Long> menuMap = new HashMap<>();
        Map<String, Long> platformMenus = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT id, route_name, type, path, permission FROM sys_menu WHERE tenant_id = ?", PLATFORM)) {
            platformMenus.put(menuKey(row), ((Number) row.get("id")).longValue());
        }
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT id, route_name, type, path, permission FROM sys_menu WHERE tenant_id = ?", tenantId)) {
            Long platformId = platformMenus.get(menuKey(row));
            if (platformId != null) {
                menuMap.put(platformId, ((Number) row.get("id")).longValue());
            }
        }

        List<Map<String, Object>> assignments = jdbc.queryForList("""
                SELECT rm.menu_id, r.code AS role_code
                FROM sys_role_menu rm
                JOIN sys_role r ON r.id = rm.role_id
                WHERE rm.tenant_id = ?
                """, PLATFORM);
        int added = 0;
        for (Map<String, Object> row : assignments) {
            Long menuId = menuMap.get(((Number) row.get("menu_id")).longValue());
            Long roleId = tenantRoles.get(String.valueOf(row.get("role_code")));
            if (menuId == null || roleId == null) {
                continue;
            }
            Integer exists = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_role_menu WHERE tenant_id = ? AND role_id = ? AND menu_id = ?",
                    Integer.class, tenantId, roleId, menuId);
            if (exists == null || exists == 0) {
                jdbc.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES (?,?,?)",
                        tenantId, roleId, menuId);
                added++;
            }
        }
        return added;
    }

    private int syncAccounts(Long tenantId) {
        List<Map<String, Object>> platformAccounts = jdbc.queryForList(
                "SELECT * FROM fin_account WHERE tenant_id = ? ORDER BY id", PLATFORM);
        Map<String, Long> tenantByCode = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT id, code FROM fin_account WHERE tenant_id = ?", tenantId)) {
            tenantByCode.put(String.valueOf(row.get("code")), ((Number) row.get("id")).longValue());
        }
        Map<Long, Long> platformToTenant = new LinkedHashMap<>();
        int added = 0;
        for (Map<String, Object> row : platformAccounts) {
            Long platformId = ((Number) row.get("id")).longValue();
            String code = String.valueOf(row.get("code"));
            Long tenantIdValue = tenantByCode.get(code);
            if (tenantIdValue == null) {
                tenantIdValue = IdWorker.getId();
                Long parent = row.get("parent_id") == null ? null : ((Number) row.get("parent_id")).longValue();
                jdbc.update("INSERT INTO fin_account (id, tenant_id, code, name, category, direction, "
                                + "parent_id, level, status, remark) VALUES (?,?,?,?,?,?,?,?,?,?)",
                        tenantIdValue, tenantId, row.get("code"), row.get("name"), row.get("category"),
                        row.get("direction"), parent == null ? null : platformToTenant.get(parent),
                        row.get("level"), row.get("status"), row.get("remark"));
                tenantByCode.put(code, tenantIdValue);
                added++;
            }
            platformToTenant.put(platformId, tenantIdValue);
        }
        return added;
    }

    private int syncDictTypes(Long tenantId) {
        Set<String> existing = new HashSet<>(jdbc.queryForList(
                "SELECT type FROM sys_dict_type WHERE tenant_id = ?", String.class, tenantId));
        int added = 0;
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT * FROM sys_dict_type WHERE tenant_id = ?", PLATFORM)) {
            String type = String.valueOf(row.get("type"));
            if (existing.add(type)) {
                jdbc.update("INSERT INTO sys_dict_type (id, tenant_id, type, name, status, remark) "
                                + "VALUES (?,?,?,?,?,?)",
                        IdWorker.getId(), tenantId, type, row.get("name"),
                        row.get("status"), row.get("remark"));
                added++;
            }
        }
        return added;
    }

    private int syncDictItems(Long tenantId) {
        Set<String> existing = new HashSet<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT type, value FROM sys_dict_item WHERE tenant_id = ?", tenantId)) {
            existing.add(row.get("type") + "|" + row.get("value"));
        }
        int added = 0;
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT * FROM sys_dict_item WHERE tenant_id = ?", PLATFORM)) {
            String key = row.get("type") + "|" + row.get("value");
            if (existing.add(key)) {
                jdbc.update("INSERT INTO sys_dict_item (id, tenant_id, type, label, value, sort, color, "
                                + "status, remark) VALUES (?,?,?,?,?,?,?,?,?)",
                        IdWorker.getId(), tenantId, row.get("type"), row.get("label"), row.get("value"),
                        row.get("sort"), row.get("color"), row.get("status"), row.get("remark"));
                added++;
            }
        }
        return added;
    }

    private int syncConfigs(Long tenantId) {
        Set<String> existing = new HashSet<>(jdbc.queryForList(
                "SELECT config_key FROM sys_config WHERE tenant_id = ?", String.class, tenantId));
        int added = 0;
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT * FROM sys_config WHERE tenant_id = ?", PLATFORM)) {
            String key = String.valueOf(row.get("config_key"));
            if (existing.add(key)) {
                jdbc.update("INSERT INTO sys_config (id, tenant_id, config_key, config_value, remark) "
                                + "VALUES (?,?,?,?,?)",
                        IdWorker.getId(), tenantId, key, row.get("config_value"), row.get("remark"));
                added++;
            }
        }
        return added;
    }

    private int syncNumberRules(Long tenantId) {
        Set<String> existing = new HashSet<>(jdbc.queryForList(
                "SELECT code FROM sys_number_rule WHERE tenant_id = ?", String.class, tenantId));
        int added = 0;
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT * FROM sys_number_rule WHERE tenant_id = ? ORDER BY id", PLATFORM)) {
            String code = String.valueOf(row.get("code"));
            if (existing.add(code)) {
                jdbc.update("INSERT INTO sys_number_rule (id, tenant_id, code, name, prefix, date_pattern, "
                                + "seq_length, reset_cycle, current_seq, current_period, status) "
                                + "VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                        IdWorker.getId(), tenantId, code, row.get("name"), row.get("prefix"),
                        row.get("date_pattern"), row.get("seq_length"), row.get("reset_cycle"),
                        0, "", row.get("status"));
                added++;
            }
        }
        return added;
    }

    private static String menuKey(Map<String, Object> row) {
        String route = row.get("route_name") == null ? "" : String.valueOf(row.get("route_name"));
        if (!route.isBlank()) {
            return route;
        }
        return row.get("type") + "|" + row.get("path") + "|" + row.get("permission");
    }
}
