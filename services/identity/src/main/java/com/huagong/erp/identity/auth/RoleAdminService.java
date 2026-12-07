package com.huagong.erp.identity.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Identity-owned role CRUD, menu/data-scope assignment and user-role binding. */
@Service
public class RoleAdminService {

    private static final String SUPER_ROLE = "R_SUPER";

    private final IdentityTenantAccess tenants;
    private final IdGenerator ids;

    public RoleAdminService(IdentityTenantAccess tenants, IdGenerator ids) {
        this.tenants = tenants;
        this.ids = ids;
    }

    public RoleAdminDtos.RolePage page(long tenantId, int current, int size,
                                       String keyword, Integer status) {
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int page = Math.max(current, 1);
        int offset = (page - 1) * safeSize;
        StringBuilder where = new StringBuilder(
                " WHERE tenant_id = ? AND deleted_at IS NULL");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (StringUtils.hasText(keyword)) {
            where.append(" AND (code LIKE ? OR name LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        if (status != null) {
            where.append(" AND status = ?");
            args.add(status);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM sys_role" + where,
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add(offset);
        List<RoleAdminDtos.RoleRecord> records = jdbc.query(
                "SELECT * FROM sys_role" + where + " ORDER BY sort, id LIMIT ? OFFSET ?",
                (rs, rowNum) -> record(rs.getLong("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("data_scope"),
                        rs.getInt("sort"), rs.getInt("status"), rs.getString("remark")),
                pageArgs.toArray());
        return new RoleAdminDtos.RolePage(records, total == null ? 0 : total,
                page, safeSize);
    }

    public List<RoleAdminDtos.RoleRecord> all(long tenantId) {
        return tenants.jdbc(tenantId).query("""
                SELECT * FROM sys_role WHERE tenant_id = ? AND deleted_at IS NULL
                ORDER BY sort, id
                """, (rs, rowNum) -> record(rs.getLong("id"), rs.getString("code"),
                rs.getString("name"), rs.getString("data_scope"), rs.getInt("sort"),
                rs.getInt("status"), rs.getString("remark")), tenantId);
    }

    public RoleAdminDtos.RoleView view(long tenantId, long roleId) {
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        List<RoleAdminDtos.RoleRecord> rows = jdbc.query("""
                SELECT * FROM sys_role
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> record(rs.getLong("id"), rs.getString("code"),
                rs.getString("name"), rs.getString("data_scope"), rs.getInt("sort"),
                rs.getInt("status"), rs.getString("remark")), tenantId, roleId);
        if (rows.isEmpty()) {
            throw AuthException.notFound("角色不存在");
        }
        RoleAdminDtos.RoleRecord role = rows.get(0);
        List<String> menuIds = jdbc.queryForList("""
                SELECT menu_id FROM sys_role_menu WHERE tenant_id = ? AND role_id = ?
                ORDER BY menu_id
                """, String.class, tenantId, roleId);
        List<String> deptIds = jdbc.queryForList("""
                SELECT dept_id FROM sys_role_dept WHERE tenant_id = ? AND role_id = ?
                ORDER BY dept_id
                """, String.class, tenantId, roleId);
        List<String> companyIds = jdbc.queryForList("""
                SELECT company_id FROM sys_role_company WHERE tenant_id = ? AND role_id = ?
                ORDER BY company_id
                """, String.class, tenantId, roleId);
        return new RoleAdminDtos.RoleView(role.id(), role.code(), role.name(),
                role.dataScope(), role.sort(), role.status(), role.remark(),
                menuIds, deptIds, companyIds);
    }

    public long create(long tenantId, RoleAdminDtos.RoleRequest request) {
        return tenants.inTransaction(tenantId, () -> {
            JdbcTemplate jdbc = tenants.jdbc(tenantId);
            ensureCodeUnique(jdbc, tenantId, request.code(), null);
            long id = ids.next();
            jdbc.update("""
                    INSERT INTO sys_role
                        (id, tenant_id, code, name, data_scope, sort, status, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, request.code(), request.name(), request.dataScope(),
                    request.sort() == null ? 0 : request.sort(),
                    request.status() == null ? 1 : request.status(), request.remark());
            return id;
        });
    }

    public void update(long tenantId, long roleId, RoleAdminDtos.RoleRequest request) {
        tenants.inTransaction(tenantId, () -> {
            JdbcTemplate jdbc = tenants.jdbc(tenantId);
            String code = roleCode(jdbc, tenantId, roleId);
            if (SUPER_ROLE.equals(code)) {
                throw AuthException.conflict("超级管理员角色不能修改");
            }
            ensureCodeUnique(jdbc, tenantId, request.code(), roleId);
            jdbc.update("""
                    UPDATE sys_role SET code = ?, name = ?, data_scope = ?, sort = ?,
                        status = ?, remark = ?
                    WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                    """, request.code(), request.name(), request.dataScope(),
                    request.sort() == null ? 0 : request.sort(),
                    request.status() == null ? 1 : request.status(),
                    request.remark(), tenantId, roleId);
            return null;
        });
    }

    public void delete(long tenantId, long roleId) {
        tenants.inTransaction(tenantId, () -> {
            JdbcTemplate jdbc = tenants.jdbc(tenantId);
            String code = roleCode(jdbc, tenantId, roleId);
            if (SUPER_ROLE.equals(code)) {
                throw AuthException.conflict("超级管理员角色不能删除");
            }
            Integer users = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_user_role WHERE tenant_id = ? AND role_id = ?",
                    Integer.class, tenantId, roleId);
            if (users != null && users > 0) {
                throw AuthException.conflict("角色已分配给用户，不能删除");
            }
            jdbc.update("""
                    UPDATE sys_role SET deleted_at = NOW(3), status = 0
                    WHERE tenant_id = ? AND id = ?
                    """, tenantId, roleId);
            jdbc.update("DELETE FROM sys_role_menu WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            jdbc.update("DELETE FROM sys_role_dept WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            jdbc.update("DELETE FROM sys_role_company WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            jdbc.update("DELETE FROM sys_role_template WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            return null;
        });
    }

    public void assignMenus(long tenantId, long roleId, List<Long> menuIds) {
        tenants.inTransaction(tenantId, () -> {
            JdbcTemplate jdbc = tenants.jdbc(tenantId);
            roleCode(jdbc, tenantId, roleId);
            List<Long> distinct = menuIds == null ? List.of()
                    : menuIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
            if (!distinct.isEmpty()) {
                String placeholders = String.join(",", java.util.Collections.nCopies(
                        distinct.size(), "?"));
                List<Object> args = new ArrayList<>();
                args.add(tenantId);
                args.addAll(distinct);
                Integer valid = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM sys_menu WHERE tenant_id = ? AND id IN ("
                                + placeholders + ") AND deleted_at IS NULL",
                        Integer.class, args.toArray());
                if (valid == null || valid != distinct.size()) {
                    throw AuthException.badRequest("存在无效的菜单");
                }
            }
            jdbc.update("DELETE FROM sys_role_menu WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            for (Long menuId : distinct) {
                jdbc.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id)"
                        + " VALUES (?, ?, ?)", tenantId, roleId, menuId);
            }
            return null;
        });
    }

    public void assignDataScope(long tenantId, long roleId, String dataScope,
                                List<Long> deptIds) {
        tenants.inTransaction(tenantId, () -> {
            JdbcTemplate jdbc = tenants.jdbc(tenantId);
            roleCode(jdbc, tenantId, roleId);
            jdbc.update("UPDATE sys_role SET data_scope = ?"
                    + " WHERE tenant_id = ? AND id = ?", dataScope, tenantId, roleId);
            jdbc.update("DELETE FROM sys_role_dept WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            if ("CUSTOM".equals(dataScope) && deptIds != null) {
                for (Long deptId : new LinkedHashSet<>(deptIds)) {
                    if (deptId != null) {
                        jdbc.update("INSERT INTO sys_role_dept (tenant_id, role_id, dept_id)"
                                + " VALUES (?, ?, ?)", tenantId, roleId, deptId);
                    }
                }
            }
            return null;
        });
    }

    /**
     * Empty list removes the role's company restriction: the role then
     * inherits every company granted to the user.
     */
    public void assignCompanies(long tenantId, long roleId, List<Long> companyIds) {
        tenants.inTransaction(tenantId, () -> {
            JdbcTemplate jdbc = tenants.jdbc(tenantId);
            roleCode(jdbc, tenantId, roleId);
            List<Long> distinct = companyIds == null ? List.of()
                    : companyIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
            if (!distinct.isEmpty()) {
                String placeholders = String.join(",", java.util.Collections.nCopies(
                        distinct.size(), "?"));
                List<Object> args = new ArrayList<>();
                args.add(tenantId);
                args.addAll(distinct);
                Integer valid = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM sys_company WHERE tenant_id = ? AND id IN ("
                                + placeholders + ") AND deleted_at IS NULL",
                        Integer.class, args.toArray());
                if (valid == null || valid != distinct.size()) {
                    throw AuthException.badRequest("存在无效的公司");
                }
            }
            jdbc.update("DELETE FROM sys_role_company WHERE tenant_id = ? AND role_id = ?",
                    tenantId, roleId);
            for (Long companyId : distinct) {
                jdbc.update("INSERT INTO sys_role_company (tenant_id, role_id, company_id)"
                        + " VALUES (?, ?, ?)", tenantId, roleId, companyId);
            }
            return null;
        });
    }

    public List<RoleAdminDtos.MenuNode> menuTree(long tenantId) {
        List<RoleAdminDtos.MenuNode> flat = tenants.jdbc(tenantId).query("""
                SELECT * FROM sys_menu
                WHERE tenant_id = ? AND deleted_at IS NULL AND status = 1
                ORDER BY sort, id
                """, (rs, rowNum) -> new RoleAdminDtos.MenuNode(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("parent_id")),
                rs.getString("route_name"), rs.getString("title"), rs.getString("type"),
                rs.getString("path"), rs.getString("component"), null,
                rs.getString("permission"), rs.getString("icon"), rs.getInt("sort"),
                rs.getInt("visible"), rs.getInt("keep_alive"), rs.getInt("constant"),
                rs.getInt("status"), List.of()), tenantId);
        return childrenOf("0", flat);
    }

    public List<Long> userRoleIds(long tenantId, long userId) {
        JdbcTemplate jdbc = tenants.jdbc(tenantId);
        requireUser(jdbc, tenantId, userId);
        return jdbc.queryForList("""
                SELECT role_id FROM sys_user_role WHERE tenant_id = ? AND user_id = ?
                ORDER BY role_id
                """, Long.class, tenantId, userId);
    }

    public void assignUserRoles(long tenantId, long userId, List<Long> roleIds) {
        tenants.inTransaction(tenantId, () -> {
            JdbcTemplate jdbc = tenants.jdbc(tenantId);
            requireUser(jdbc, tenantId, userId);
            List<Long> distinct = roleIds == null ? List.of()
                    : roleIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
            if (!distinct.isEmpty()) {
                String placeholders = String.join(",", java.util.Collections.nCopies(
                        distinct.size(), "?"));
                List<Object> args = new ArrayList<>();
                args.add(tenantId);
                args.addAll(distinct);
                Integer valid = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM sys_role WHERE tenant_id = ? AND id IN ("
                                + placeholders + ") AND deleted_at IS NULL",
                        Integer.class, args.toArray());
                if (valid == null || valid != distinct.size()) {
                    throw AuthException.badRequest("存在无效的角色");
                }
            }
            jdbc.update("DELETE FROM sys_user_role WHERE tenant_id = ? AND user_id = ?",
                    tenantId, userId);
            for (Long roleId : distinct) {
                jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id)"
                        + " VALUES (?, ?, ?)", tenantId, userId, roleId);
            }
            return null;
        });
    }

    private RoleAdminDtos.RoleRecord record(long id, String code, String name,
                                            String dataScope, int sort, int status,
                                            String remark) {
        return new RoleAdminDtos.RoleRecord(String.valueOf(id), code, name, dataScope,
                sort, status, remark);
    }

    private String roleCode(JdbcTemplate jdbc, long tenantId, long roleId) {
        List<String> codes = jdbc.queryForList("""
                SELECT code FROM sys_role
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, String.class, tenantId, roleId);
        if (codes.isEmpty()) {
            throw AuthException.notFound("角色不存在");
        }
        return codes.get(0);
    }

    private void ensureCodeUnique(JdbcTemplate jdbc, long tenantId, String code,
                                  Long excludeId) {
        String sql = "SELECT COUNT(*) FROM sys_role WHERE tenant_id = ? AND code = ?"
                + " AND deleted_at IS NULL";
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(code);
        if (excludeId != null) {
            sql += " AND id <> ?";
            args.add(excludeId);
        }
        Integer count = jdbc.queryForObject(sql, Integer.class, args.toArray());
        if (count != null && count > 0) {
            throw AuthException.conflict("角色编码已存在");
        }
    }

    private void requireUser(JdbcTemplate jdbc, long tenantId, long userId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_user
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, Integer.class, tenantId, userId);
        if (count == null || count == 0) {
            throw AuthException.notFound("用户不存在");
        }
    }

    private List<RoleAdminDtos.MenuNode> childrenOf(String parentId,
                                                    List<RoleAdminDtos.MenuNode> all) {
        List<RoleAdminDtos.MenuNode> result = new ArrayList<>();
        for (RoleAdminDtos.MenuNode node : all) {
            if (!parentId.equals(node.parentId())) {
                continue;
            }
            List<RoleAdminDtos.MenuNode> children = childrenOf(node.id(), all);
            result.add(new RoleAdminDtos.MenuNode(node.id(), node.parentId(),
                    node.routeName(), node.title(), node.type(), node.path(),
                    node.component(), node.redirect(), node.permission(), node.icon(),
                    node.sort(), node.visible(), node.keepAlive(), node.constant(),
                    node.status(), children));
        }
        return result;
    }
}
