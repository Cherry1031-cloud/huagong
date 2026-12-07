package com.huagong.erp.identity.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class PermissionTemplateService {

    private static final Set<String> ITEM_TYPES = Set.of(
            "MENU", "BUTTON", "DATA_SCOPE", "DEPT", "COMPANY", "MOBILE");
    private static final Set<String> DATA_SCOPES = Set.of(
            "ALL", "DEPT_AND_CHILD", "DEPT", "SELF", "CUSTOM");

    private final IdentityTenantAccess tenants;
    private final IdGenerator ids;

    public PermissionTemplateService(IdentityTenantAccess tenants, IdGenerator ids) {
        this.tenants = tenants;
        this.ids = ids;
    }

    public List<PermissionTemplateDtos.TemplateView> list(long tenantId, String keyword,
                                                          Integer status) {
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM sys_permission_template
                WHERE tenant_id = ? AND deleted_at IS NULL
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (StringUtils.hasText(keyword)) {
            sql.append(" AND (code LIKE ? OR name LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        if (status != null) {
            sql.append(" AND status = ?");
            args.add(status);
        }
        sql.append(" ORDER BY id DESC");
        return jdbc.query(sql.toString(),
                (rs, rowNum) -> view(jdbc, tenantId, rs.getLong("id"),
                        rs.getString("code"), rs.getString("name"),
                        rs.getString("scope_type"), rs.getInt("status"),
                        rs.getString("remark")), args.toArray());
    }

    public PermissionTemplateDtos.TemplateView get(long tenantId, long id) {
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        List<PermissionTemplateDtos.TemplateView> rows = jdbc.query("""
                SELECT * FROM sys_permission_template
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> view(jdbc, tenantId, rs.getLong("id"),
                        rs.getString("code"), rs.getString("name"),
                        rs.getString("scope_type"), rs.getInt("status"),
                        rs.getString("remark")), tenantId, id);
        if (rows.isEmpty()) {
            throw AuthException.notFound("权限模板不存在");
        }
        return rows.get(0);
    }

    public long create(long tenantId, PermissionTemplateDtos.TemplateRequest request) {
        validateItems(request.items());
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_permission_template
                WHERE tenant_id = ? AND code = ? AND deleted_at IS NULL
                """, Integer.class, tenantId, request.code());
        if (existing != null && existing > 0) {
            throw AuthException.conflict("权限模板编码已存在");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO sys_permission_template
                    (id, tenant_id, code, name, scope_type, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, request.code(), request.name(),
                scope(request.scopeType()), request.status() == null ? 1 : request.status(),
                request.remark());
        writeItems(jdbc, tenantId, id, request.items());
        return id;
    }

    public void update(long tenantId, long id,
                       PermissionTemplateDtos.TemplateRequest request) {
        validateItems(request.items());
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        requireTemplate(jdbc, tenantId, id);
        Integer conflict = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_permission_template
                WHERE tenant_id = ? AND code = ? AND id <> ? AND deleted_at IS NULL
                """, Integer.class, tenantId, request.code(), id);
        if (conflict != null && conflict > 0) {
            throw AuthException.conflict("权限模板编码已存在");
        }
        jdbc.update("""
                UPDATE sys_permission_template SET code = ?, name = ?, scope_type = ?,
                    status = ?, remark = ? WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, request.code(), request.name(), scope(request.scopeType()),
                request.status() == null ? 1 : request.status(), request.remark(),
                tenantId, id);
        jdbc.update("DELETE FROM sys_permission_template_item"
                + " WHERE tenant_id = ? AND template_id = ?", tenantId, id);
        writeItems(jdbc, tenantId, id, request.items());
    }

    public void delete(long tenantId, long id) {
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        requireTemplate(jdbc, tenantId, id);
        jdbc.update("""
                UPDATE sys_permission_template SET deleted_at = NOW(3), status = 0
                WHERE tenant_id = ? AND id = ?
                """, tenantId, id);
        jdbc.update("DELETE FROM sys_role_template WHERE tenant_id = ? AND template_id = ?",
                tenantId, id);
    }

    public PermissionTemplateDtos.ApplyResult applyToRole(long tenantId, long templateId,
                                                          long roleId) {
        PermissionTemplateDtos.TemplateView template = get(tenantId, templateId);
        if (template.items().isEmpty()) {
            throw AuthException.badRequest("模板没有可应用的权限项");
        }
        return tenants.inTransaction(tenantId, () -> {
            JdbcTemplate jdbc = tenants.jdbc(tenantId);
            List<Map<String, Object>> roles = jdbc.queryForList("""
                    SELECT id, data_scope FROM sys_role
                    WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                    """, tenantId, roleId);
            if (roles.isEmpty()) {
                throw AuthException.notFound("角色不存在");
            }
            String currentScope = String.valueOf(roles.get(0).get("data_scope"));

            Map<String, Set<Long>> menuIdsByPermission = new LinkedHashMap<>();
            Map<Long, Long> parentById = new LinkedHashMap<>();
            Map<Long, String> routeNameById = new LinkedHashMap<>();
            jdbc.query("""
                    SELECT id, parent_id, route_name, permission FROM sys_menu
                    WHERE tenant_id = ? AND deleted_at IS NULL AND status = 1
                    """, rs -> {
                        long menuId = rs.getLong("id");
                        long parentId = rs.getLong("parent_id");
                        parentById.put(menuId, parentId);
                        routeNameById.put(menuId, rs.getString("route_name"));
                        String permission = rs.getString("permission");
                        if (StringUtils.hasText(permission)) {
                            menuIdsByPermission.computeIfAbsent(permission,
                                    key -> new LinkedHashSet<>()).add(menuId);
                        }
                    }, tenantId);
            Set<Long> mobileMenuIds = mobileMenuIds(parentById, routeNameById);

            Set<Long> resolvedMenus = new LinkedHashSet<>();
            String dataScope = null;
            List<Long> deptIds = new ArrayList<>();
            Set<Long> companyIds = new LinkedHashSet<>();
            for (PermissionTemplateDtos.ItemView item : template.items()) {
                switch (item.itemType()) {
                    case "MENU", "BUTTON", "MOBILE" -> {
                        Set<Long> matched = menuIdsByPermission.get(item.itemValue());
                        if (matched == null) {
                            Long numeric = numericId(item.itemValue());
                            if (numeric != null && parentById.containsKey(numeric)) {
                                matched = Set.of(numeric);
                            }
                        }
                        if ("MOBILE".equals(item.itemType()) && matched != null) {
                            matched = matched.stream().filter(mobileMenuIds::contains)
                                    .collect(java.util.stream.Collectors.toCollection(
                                            LinkedHashSet::new));
                        }
                        if (matched == null || matched.isEmpty()) {
                            throw AuthException.badRequest(
                                    ("MOBILE".equals(item.itemType())
                                            ? "移动端菜单不存在: " : "菜单/按钮权限不存在: ")
                                            + item.itemValue());
                        }
                        for (Long menuId : matched) {
                            addWithParents(menuId, parentById, resolvedMenus);
                        }
                    }
                    case "DATA_SCOPE" -> {
                        String scope = item.itemValue().toUpperCase(Locale.ROOT);
                        if (!DATA_SCOPES.contains(scope)) {
                            throw AuthException.badRequest("数据范围不合法: " + scope);
                        }
                        dataScope = scope;
                    }
                    case "DEPT" -> {
                        Long deptId = numericId(item.itemValue());
                        if (deptId == null) {
                            throw AuthException.badRequest("部门 ID 不合法: " + item.itemValue());
                        }
                        deptIds.add(deptId);
                    }
                    case "COMPANY" -> {
                        Long companyId = numericId(item.itemValue());
                        if (companyId == null) {
                            throw AuthException.badRequest(
                                    "公司 ID 不合法: " + item.itemValue());
                        }
                        Integer exists = jdbc.queryForObject("""
                                SELECT COUNT(*) FROM sys_company
                                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                                """, Integer.class, tenantId, companyId);
                        if (exists == null || exists == 0) {
                            throw AuthException.badRequest(
                                    "公司不存在: " + item.itemValue());
                        }
                        companyIds.add(companyId);
                    }
                    default -> throw AuthException.badRequest("不支持的模板项: " + item.itemType());
                }
            }

            jdbc.update("DELETE FROM sys_role_menu WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            for (Long menuId : resolvedMenus) {
                jdbc.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id)"
                        + " VALUES (?, ?, ?)", tenantId, roleId, menuId);
            }

            String effectiveScope = dataScope == null ? currentScope : dataScope;
            jdbc.update("UPDATE sys_role SET data_scope = ? WHERE tenant_id = ? AND id = ?",
                    effectiveScope, tenantId, roleId);
            jdbc.update("DELETE FROM sys_role_dept WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            if ("CUSTOM".equals(effectiveScope)) {
                for (Long deptId : deptIds) {
                    jdbc.update("INSERT INTO sys_role_dept (tenant_id, role_id, dept_id)"
                            + " VALUES (?, ?, ?)", tenantId, roleId, deptId);
                }
            }

            if (!companyIds.isEmpty()) {
                jdbc.update("DELETE FROM sys_role_company WHERE tenant_id = ? AND role_id = ?",
                        tenantId, roleId);
                for (Long companyId : companyIds) {
                    jdbc.update("INSERT INTO sys_role_company (tenant_id, role_id, company_id)"
                            + " VALUES (?, ?, ?)", tenantId, roleId, companyId);
                }
            }

            jdbc.update("DELETE FROM sys_role_template WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            jdbc.update("""
                    INSERT INTO sys_role_template (tenant_id, role_id, template_id, applied_at)
                    VALUES (?, ?, ?, NOW(3))
                    """, tenantId, roleId, templateId);
            return new PermissionTemplateDtos.ApplyResult(roleId, effectiveScope,
                    resolvedMenus.size(), "CUSTOM".equals(effectiveScope) ? deptIds.size() : 0,
                    companyIds.size());
        });
    }

    public PermissionTemplateDtos.RoleTemplateView roleTemplate(long tenantId, long roleId) {
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        List<PermissionTemplateDtos.RoleTemplateView> rows = jdbc.query("""
                SELECT rt.role_id, rt.template_id, t.name, rt.applied_at
                FROM sys_role_template rt
                JOIN sys_permission_template t
                  ON t.id = rt.template_id AND t.tenant_id = rt.tenant_id
                WHERE rt.tenant_id = ? AND rt.role_id = ?
                """, (rs, rowNum) -> new PermissionTemplateDtos.RoleTemplateView(
                        String.valueOf(rs.getLong("role_id")),
                        String.valueOf(rs.getLong("template_id")),
                        rs.getString("name"),
                        String.valueOf(rs.getObject("applied_at", LocalDateTime.class))),
                tenantId, roleId);
        if (rows.isEmpty()) {
            throw AuthException.notFound("角色未应用权限模板");
        }
        return rows.get(0);
    }

    private PermissionTemplateDtos.TemplateView view(
            JdbcTemplate jdbc, long tenantId, long id, String code, String name,
            String scopeType, int status, String remark) {
        List<PermissionTemplateDtos.ItemView> items = jdbc.query("""
                SELECT item_type, item_value FROM sys_permission_template_item
                WHERE tenant_id = ? AND template_id = ? ORDER BY id
                """, (rs, rowNum) -> new PermissionTemplateDtos.ItemView(
                        rs.getString("item_type"), rs.getString("item_value")),
                tenantId, id);
        return new PermissionTemplateDtos.TemplateView(String.valueOf(id), code, name,
                scopeType, status, remark, items);
    }

    private void validateItems(List<PermissionTemplateDtos.ItemRequest> items) {
        if (items == null) {
            return;
        }
        for (PermissionTemplateDtos.ItemRequest item : items) {
            String type = item.itemType().toUpperCase(Locale.ROOT);
            if (!ITEM_TYPES.contains(type)) {
                throw AuthException.badRequest("不支持的模板项类型: " + item.itemType());
            }
        }
    }

    private void writeItems(JdbcTemplate jdbc, long tenantId, long templateId,
                            List<PermissionTemplateDtos.ItemRequest> items) {
        if (items == null) {
            return;
        }
        for (PermissionTemplateDtos.ItemRequest item : items) {
            jdbc.update("""
                    INSERT INTO sys_permission_template_item
                        (id, tenant_id, template_id, item_type, item_value)
                    VALUES (?, ?, ?, ?, ?)
                    """, ids.next(), tenantId, templateId,
                    item.itemType().toUpperCase(Locale.ROOT), item.itemValue().trim());
        }
    }

    private void requireTemplate(JdbcTemplate jdbc, long tenantId, long id) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_permission_template
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, Integer.class, tenantId, id);
        if (count == null || count == 0) {
            throw AuthException.notFound("权限模板不存在");
        }
    }

    /** Menu ids that live under the root menu with route_name {@code mobile}. */
    private Set<Long> mobileMenuIds(Map<Long, Long> parentById,
                                    Map<Long, String> routeNameById) {
        Set<Long> roots = new LinkedHashSet<>();
        routeNameById.forEach((id, routeName) -> {
            if ("mobile".equals(routeName)
                    && parentById.getOrDefault(id, 0L) == 0L) {
                roots.add(id);
            }
        });
        Set<Long> mobileIds = new LinkedHashSet<>();
        for (Long menuId : parentById.keySet()) {
            Long current = menuId;
            int guard = 0;
            while (current != null && current > 0 && guard++ < 20) {
                if (roots.contains(current)) {
                    mobileIds.add(menuId);
                    break;
                }
                current = parentById.get(current);
            }
        }
        return mobileIds;
    }

    private void addWithParents(Long menuId, Map<Long, Long> parentById, Set<Long> result) {
        Long current = menuId;
        int guard = 0;
        while (current != null && current > 0 && guard++ < 20) {
            result.add(current);
            current = parentById.get(current);
        }
    }

    private String scope(String value) {
        return StringUtils.hasText(value) ? value.toUpperCase(Locale.ROOT) : "ROLE";
    }

    private Long numericId(String value) {
        try {
            return Long.parseLong(value.trim());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
