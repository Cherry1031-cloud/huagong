package com.huagong.erp.platform.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 为新租户复制平台基础数据：部门、岗位、菜单、角色、角色授权、管理员、编号规则、
 * 字典、会计科目、提成规则与系统参数。
 */
@Service
@RequiredArgsConstructor
public class TenantProvisionService {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public void provision(Long tenantId, String adminUsername, String adminPassword) {
        createDefaultCompany(tenantId);
        Map<Long, Long> deptMap = cloneDepts(tenantId);
        Map<Long, Long> postMap = clonePosts(tenantId);
        Map<Long, Long> menuMap = cloneMenus(tenantId);
        Map<Long, Long> roleMap = cloneRoles(tenantId);
        cloneRoleMenus(tenantId, roleMap, menuMap);
        cloneRoleDepts(tenantId, roleMap);
        cloneDicts(tenantId);
        cloneConfigs(tenantId);
        cloneAccounts(tenantId);
        cloneCurrencies(tenantId);
        clonePrintTemplates(tenantId);
        cloneCommissionRules(tenantId);
        cloneNumberRules(tenantId);
        createAdmin(tenantId, adminUsername, adminPassword, deptMap, postMap, roleMap);
    }

    private void createDefaultCompany(Long tenantId) {
        String name = jdbc.queryForObject(
                "SELECT name FROM sys_tenant WHERE id = ?", String.class, tenantId);
        jdbc.update("INSERT INTO sys_company (id, tenant_id, code, name, sort, status, is_default, "
                        + "created_at, updated_at, version) VALUES (?,?,?,?,?,?,?,NOW(3),NOW(3),0)",
                IdWorker.getId(), tenantId, "default", name, 0, 1, 1);
    }

    private Map<Long, Long> cloneDepts(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_dept WHERE tenant_id = 1 ORDER BY id");
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            idMap.put(((Number) row.get("id")).longValue(), IdWorker.getId());
        }
        for (Map<String, Object> row : rows) {
            Long oldId = ((Number) row.get("id")).longValue();
            Long newId = idMap.get(oldId);
            Long parent = row.get("parent_id") == null ? 0L : ((Number) row.get("parent_id")).longValue();
            jdbc.update("INSERT INTO sys_dept (id, tenant_id, parent_id, name, code, leader, sort, status) "
                            + "VALUES (?,?,?,?,?,?,?,?)",
                    newId, tenantId, parent == 0 ? 0 : idMap.getOrDefault(parent, 0L),
                    row.get("name"), row.get("code"), row.get("leader"), row.get("sort"), row.get("status"));
        }
        return idMap;
    }

    private Map<Long, Long> clonePosts(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_post WHERE tenant_id = 1 ORDER BY id");
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Long newId = IdWorker.getId();
            idMap.put(((Number) row.get("id")).longValue(), newId);
            jdbc.update("INSERT INTO sys_post (id, tenant_id, code, name, sort, status) VALUES (?,?,?,?,?,?)",
                    newId, tenantId, row.get("code"), row.get("name"), row.get("sort"), row.get("status"));
        }
        return idMap;
    }

    private Map<Long, Long> cloneMenus(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_menu WHERE tenant_id = 1 ORDER BY id");
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            if (isPlatformOnly(row)) {
                continue;
            }
            idMap.put(((Number) row.get("id")).longValue(), IdWorker.getId());
        }
        for (Map<String, Object> row : rows) {
            if (isPlatformOnly(row)) {
                continue;
            }
            Long oldId = ((Number) row.get("id")).longValue();
            Long parent = ((Number) row.get("parent_id")).longValue();
            jdbc.update("INSERT INTO sys_menu (id, tenant_id, parent_id, route_name, title, type, path, "
                            + "component, redirect, permission, icon, sort, visible, keep_alive, constant, status, "
                            + "platform_managed) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    idMap.get(oldId), tenantId, parent == 0 ? 0 : idMap.getOrDefault(parent, 0L),
                    row.get("route_name"), row.get("title"), row.get("type"), row.get("path"),
                    row.get("component"), row.get("redirect"), row.get("permission"), row.get("icon"),
                    row.get("sort"), row.get("visible"), row.get("keep_alive"), row.get("constant"),
                    row.get("status"), 1);
        }
        return idMap;
    }

    private Map<Long, Long> cloneRoles(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_role WHERE tenant_id = 1 ORDER BY id");
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Long newId = IdWorker.getId();
            idMap.put(((Number) row.get("id")).longValue(), newId);
            jdbc.update("INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status, remark) "
                            + "VALUES (?,?,?,?,?,?,?,?)",
                    newId, tenantId, row.get("code"), row.get("name"), row.get("data_scope"),
                    row.get("sort"), row.get("status"), row.get("remark"));
        }
        return idMap;
    }

    private void cloneRoleMenus(Long tenantId, Map<Long, Long> roleMap, Map<Long, Long> menuMap) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_role_menu WHERE tenant_id = 1");
        for (Map<String, Object> row : rows) {
            Long roleId = ((Number) row.get("role_id")).longValue();
            Long menuId = ((Number) row.get("menu_id")).longValue();
            if (!roleMap.containsKey(roleId) || !menuMap.containsKey(menuId)) {
                continue;
            }
            jdbc.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES (?,?,?)",
                    tenantId, roleMap.get(roleId), menuMap.get(menuId));
        }
    }

    private void cloneRoleDepts(Long tenantId, Map<Long, Long> roleMap) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_role_dept WHERE tenant_id = 1");
        for (Map<String, Object> row : rows) {
            Long roleId = ((Number) row.get("role_id")).longValue();
            if (!roleMap.containsKey(roleId)) {
                continue;
            }
            jdbc.update("INSERT INTO sys_role_dept (tenant_id, role_id, dept_id) VALUES (?,?,?)",
                    tenantId, roleMap.get(roleId), row.get("dept_id"));
        }
    }

    private void cloneDicts(Long tenantId) {
        List<Map<String, Object>> types = jdbc.queryForList(
                "SELECT * FROM sys_dict_type WHERE tenant_id = 1");
        for (Map<String, Object> row : types) {
            jdbc.update("INSERT INTO sys_dict_type (id, tenant_id, type, name, status, remark) "
                            + "VALUES (?,?,?,?,?,?)",
                    IdWorker.getId(), tenantId, row.get("type"), row.get("name"),
                    row.get("status"), row.get("remark"));
        }
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT * FROM sys_dict_item WHERE tenant_id = 1");
        for (Map<String, Object> row : items) {
            jdbc.update("INSERT INTO sys_dict_item (id, tenant_id, type, label, value, sort, color, "
                            + "status, remark) VALUES (?,?,?,?,?,?,?,?,?)",
                    IdWorker.getId(), tenantId, row.get("type"), row.get("label"), row.get("value"),
                    row.get("sort"), row.get("color"), row.get("status"), row.get("remark"));
        }
    }

    private void cloneConfigs(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_config WHERE tenant_id = 1");
        for (Map<String, Object> row : rows) {
            jdbc.update("INSERT INTO sys_config (id, tenant_id, config_key, config_value, remark) "
                            + "VALUES (?,?,?,?,?)",
                    IdWorker.getId(), tenantId, row.get("config_key"), row.get("config_value"),
                    row.get("remark"));
        }
    }

    private void cloneAccounts(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM fin_account WHERE tenant_id = 1 ORDER BY id");
        Map<Long, Long> idMap = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            idMap.put(((Number) row.get("id")).longValue(), IdWorker.getId());
        }
        for (Map<String, Object> row : rows) {
            Long oldId = ((Number) row.get("id")).longValue();
            Long parent = row.get("parent_id") == null ? null : ((Number) row.get("parent_id")).longValue();
            jdbc.update("INSERT INTO fin_account (id, tenant_id, code, name, category, direction, "
                            + "parent_id, level, status, remark) VALUES (?,?,?,?,?,?,?,?,?,?)",
                    idMap.get(oldId), tenantId, row.get("code"), row.get("name"), row.get("category"),
                    row.get("direction"), parent == null ? null : idMap.getOrDefault(parent, null),
                    row.get("level"), row.get("status"), row.get("remark"));
        }
    }

    private void cloneCurrencies(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM fin_currency WHERE tenant_id = 1 AND deleted_at IS NULL ORDER BY code");
        for (Map<String, Object> row : rows) {
            jdbc.update("INSERT INTO fin_currency (id, tenant_id, code, name, symbol, rate_to_base, status, remark) "
                            + "VALUES (?,?,?,?,?,?,?,?)",
                    IdWorker.getId(), tenantId, row.get("code"), row.get("name"), row.get("symbol"),
                    row.get("rate_to_base"), row.get("status"), row.get("remark"));
        }
    }

    private void clonePrintTemplates(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_print_template WHERE tenant_id = 1 ORDER BY id");
        for (Map<String, Object> row : rows) {
            jdbc.update("INSERT INTO sys_print_template (id, tenant_id, biz_type, code, name, content, status) "
                            + "VALUES (?,?,?,?,?,?,?)",
                    IdWorker.getId(), tenantId, row.get("biz_type"), row.get("code"),
                    row.get("name"), row.get("content"), row.get("status"));
        }
    }

    private void cloneCommissionRules(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM fin_commission_rule WHERE tenant_id = 1 ORDER BY id");
        for (Map<String, Object> row : rows) {
            jdbc.update("INSERT INTO fin_commission_rule (id, tenant_id, name, min_profit, max_profit, "
                            + "rate, status, remark) VALUES (?,?,?,?,?,?,?,?)",
                    IdWorker.getId(), tenantId, row.get("name"), row.get("min_profit"),
                    row.get("max_profit"), row.get("rate"), row.get("status"), row.get("remark"));
        }
    }

    private void cloneNumberRules(Long tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_number_rule WHERE tenant_id = 1 ORDER BY id");
        for (Map<String, Object> row : rows) {
            jdbc.update("INSERT INTO sys_number_rule (id, tenant_id, code, name, prefix, date_pattern, "
                            + "seq_length, reset_cycle, current_seq, current_period, status) "
                            + "VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                    IdWorker.getId(), tenantId, row.get("code"), row.get("name"), row.get("prefix"),
                    row.get("date_pattern"), row.get("seq_length"), row.get("reset_cycle"),
                    0, "", row.get("status"));
        }
    }

    private void createAdmin(Long tenantId, String username, String password,
                             Map<Long, Long> deptMap, Map<Long, Long> postMap, Map<Long, Long> roleMap) {
        Long deptId = deptMap.values().stream().findFirst().orElse(null);
        Long postId = postMap.values().stream().findFirst().orElse(null);
        Long userId = IdWorker.getId();
        jdbc.update("INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, phone, "
                        + "dept_id, post_id, status) VALUES (?,?,?,?,?,?,?,?,?)",
                userId, tenantId, username, passwordEncoder.encode(password), "租户管理员", null,
                deptId, postId, 1);
        Long superRole = roleMap.entrySet().stream()
                .filter(entry -> isSuperRole(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseGet(() -> roleMap.values().stream().findFirst().orElse(null));
        if (superRole != null) {
            jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (?,?,?)",
                    tenantId, userId, superRole);
        }
    }

    private static boolean isPlatformOnly(Map<String, Object> row) {
        Object value = row.get("platform_only");
        return value instanceof Number number && number.intValue() == 1;
    }

    private boolean isSuperRole(Long oldRoleId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role WHERE tenant_id = 1 AND id = ? AND code = 'R_SUPER'",
                Integer.class, oldRoleId);
        return count != null && count > 0;
    }
}
