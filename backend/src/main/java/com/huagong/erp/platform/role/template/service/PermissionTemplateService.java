package com.huagong.erp.platform.role.template.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.menu.entity.SysMenu;
import com.huagong.erp.platform.menu.mapper.SysMenuMapper;
import com.huagong.erp.platform.role.dto.DataScopeRequest;
import com.huagong.erp.platform.role.dto.IdsRequest;
import com.huagong.erp.platform.role.entity.SysRole;
import com.huagong.erp.platform.role.mapper.SysRoleMapper;
import com.huagong.erp.platform.role.service.RoleService;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.ApplyResult;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.ChangeView;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.Item;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.Payload;
import com.huagong.erp.platform.role.template.dto.PermissionTemplateDtos.View;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class PermissionTemplateService {

    private static final Set<String> ITEM_TYPES = Set.of("MENU", "BUTTON", "DATA_SCOPE", "DEPT", "COMPANY", "MOBILE");
    private static final Set<String> DATA_SCOPES = Set.of("ALL", "DEPT", "DEPT_AND_CHILD", "SELF", "CUSTOM");
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final JdbcTemplate jdbc;
    private final RoleService roleService;
    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;

    public List<View> list(Long requestedTenantId, String keyword, Integer status) {
        return inTenant(requestedTenantId, () -> {
            long tenantId = TenantContext.getOrDefault();
            StringBuilder sql = new StringBuilder(
                    "SELECT id, code, name, scope_type, status, remark, created_at FROM sys_permission_template "
                            + "WHERE tenant_id = ? AND deleted_at IS NULL");
            List<Object> args = new ArrayList<>();
            args.add(tenantId);
            if (StringUtils.hasText(keyword)) {
                sql.append(" AND (code LIKE ? OR name LIKE ?)");
                String like = "%" + keyword.trim() + "%";
                args.add(like);
                args.add(like);
            }
            if (status != null) {
                sql.append(" AND status = ?");
                args.add(status);
            }
            sql.append(" ORDER BY id DESC");
            List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), args.toArray());
            List<View> result = new ArrayList<>();
            for (Map<String, Object> r : rows) {
                long id = ((Number) r.get("id")).longValue();
                result.add(new View(String.valueOf(id), str(r.get("code")), str(r.get("name")),
                        str(r.get("scopeType") != null ? r.get("scopeType") : r.get("scope_type")),
                        ((Number) r.get("status")).intValue(), str(r.get("remark")),
                        itemsOf(id, tenantId), str(r.get("created_at"))));
            }
            return result;
        });
    }

    public View view(Long id, Long requestedTenantId) {
        return inTenant(requestedTenantId, () -> requireTemplate(id));
    }

    @Transactional
    public String create(Payload payload, Long requestedTenantId) {
        return inTenant(requestedTenantId, () -> {
            long tenantId = TenantContext.getOrDefault();
            String code = payload.code().trim();
            validateItems(payload.items());
            Long dup = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_permission_template WHERE tenant_id = ? AND code = ? AND deleted_at IS NULL",
                    Long.class, tenantId, code);
            if (dup != null && dup > 0) {
                throw BizException.conflict("模板编码已存在：" + code);
            }
            long id = IdWorker.getId();
            int st = payload.status() == null ? 1 : payload.status();
            jdbc.update("""
                    INSERT INTO sys_permission_template (id, tenant_id, code, name, scope_type, status, remark, version)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 0)
                    """, id, tenantId, code, payload.name().trim(),
                    StringUtils.hasText(payload.scopeType()) ? payload.scopeType() : "ROLE", st, payload.remark());
            replaceItems(id, tenantId, payload.items());
            recordChange(tenantId, "TEMPLATE", String.valueOf(id), "CREATE_TEMPLATE", null, payloadSummary(payload));
            return String.valueOf(id);
        });
    }

    @Transactional
    public void update(Long id, Payload payload, Long requestedTenantId) {
        inTenant(requestedTenantId, () -> {
            long tenantId = TenantContext.getOrDefault();
            View before = requireTemplate(id);
            String code = payload.code().trim();
            validateItems(payload.items());
            Long dup = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_permission_template WHERE tenant_id = ? AND code = ? AND id <> ? AND deleted_at IS NULL",
                    Long.class, tenantId, code, id);
            if (dup != null && dup > 0) {
                throw BizException.conflict("模板编码已存在：" + code);
            }
            jdbc.update("""
                    UPDATE sys_permission_template
                    SET code = ?, name = ?, scope_type = ?, status = ?, remark = ?, updated_at = NOW(3), version = version + 1
                    WHERE id = ? AND tenant_id = ?
                    """, code, payload.name().trim(),
                    StringUtils.hasText(payload.scopeType()) ? payload.scopeType() : "ROLE",
                    payload.status() == null ? 1 : payload.status(), payload.remark(), id, tenantId);
            jdbc.update("DELETE FROM sys_permission_template_item WHERE template_id = ? AND tenant_id = ?", id, tenantId);
            replaceItems(id, tenantId, payload.items());
            recordChange(tenantId, "TEMPLATE", String.valueOf(id), "UPDATE_TEMPLATE",
                    before.items().toString(), payloadSummary(payload));
            return null;
        });
    }

    @Transactional
    public void delete(Long id, Long requestedTenantId) {
        inTenant(requestedTenantId, () -> {
            long tenantId = TenantContext.getOrDefault();
            View before = requireTemplate(id);
            jdbc.update("UPDATE sys_permission_template SET deleted_at = NOW(3), updated_at = NOW(3), version = version + 1 "
                    + "WHERE id = ? AND tenant_id = ?", id, tenantId);
            jdbc.update("DELETE FROM sys_permission_template_item WHERE template_id = ? AND tenant_id = ?", id, tenantId);
            recordChange(tenantId, "TEMPLATE", String.valueOf(id), "DELETE_TEMPLATE",
                    before.items().toString(), null);
            return null;
        });
    }

    @Transactional
    public ApplyResult apply(Long id, String roleIdStr, Long requestedTenantId) {
        return inTenant(requestedTenantId, () -> {
            long tenantId = TenantContext.getOrDefault();
            View template = requireTemplate(id);
            if (roleIdStr == null || roleIdStr.isBlank()) {
                throw BizException.badRequest("请选择要应用的角色");
            }
            long roleId;
            try {
                roleId = Long.parseLong(roleIdStr.trim());
            } catch (NumberFormatException e) {
                throw BizException.badRequest("角色 ID 不合法");
            }
            SysRole role = roleMapper.selectById(roleId);
            if (role == null) {
                throw BizException.notFound("角色不存在");
            }
            boolean superUser = CurrentUser.require().roles() != null
                    && CurrentUser.require().roles().contains("R_SUPER");
            if ("R_SUPER".equals(role.getCode()) && !superUser) {
                throw new BizException(ErrorCode.FORBIDDEN, "只有超级管理员可以修改超级管理员角色权限");
            }

            Set<Long> menuIds = new LinkedHashSet<>();
            List<Long> deptIds = new ArrayList<>();
            List<Long> companyIds = new ArrayList<>();
            String dataScope = role.getDataScope();
            boolean hasDataScopeItem = false;

            for (Item item : template.items()) {
                if (item.itemValue() == null || item.itemValue().isBlank()) {
                    continue;
                }
                String val = item.itemValue().trim();
                switch (item.itemType()) {
                    case "MENU", "BUTTON", "MOBILE" -> menuIds.addAll(resolveMenuIds(val));
                    case "DATA_SCOPE" -> {
                        if (!DATA_SCOPES.contains(val)) {
                            throw BizException.badRequest("数据范围不合法：" + val);
                        }
                        dataScope = val;
                        hasDataScopeItem = true;
                    }
                    case "DEPT" -> deptIds.add(parseNumericId(val, "部门"));
                    case "COMPANY" -> companyIds.add(parseNumericId(val, "公司"));
                    default -> throw BizException.badRequest("不支持的权限项类型：" + item.itemType());
                }
            }

            Map<String, Object> before = snapshotRole(roleId, tenantId);
            String appliedDataScope = hasDataScopeItem ? dataScope : role.getDataScope();
            if (!menuIds.isEmpty()) {
                roleService.assignMenus(roleId, new IdsRequest(new ArrayList<>(menuIds)));
            }
            if (hasDataScopeItem || !deptIds.isEmpty()) {
                if (!hasDataScopeItem && !"CUSTOM".equals(appliedDataScope)) {
                    appliedDataScope = "CUSTOM";
                }
                roleService.assignDataScope(roleId, new DataScopeRequest(appliedDataScope, deptIds));
            }
            if (!companyIds.isEmpty()) {
                roleService.assignCompanies(roleId, new IdsRequest(companyIds));
            }

            jdbc.update("DELETE FROM sys_role_template WHERE tenant_id = ? AND role_id = ?", tenantId, roleId);
            jdbc.update("INSERT INTO sys_role_template (tenant_id, role_id, template_id, applied_at) VALUES (?, ?, ?, NOW(3))",
                    tenantId, roleId, id);

            Long menuCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = ? AND tenant_id = ?", Long.class, roleId, tenantId);
            Long deptCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_role_dept WHERE role_id = ? AND tenant_id = ?", Long.class, roleId, tenantId);
            Long companyCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_role_company WHERE role_id = ? AND tenant_id = ?", Long.class, roleId, tenantId);
            recordChange(tenantId, "ROLE", String.valueOf(roleId), "APPLY_TEMPLATE",
                    before.toString(), Map.of("template", template.code(), "dataScope", appliedDataScope,
                            "menuCount", menuCount, "deptCount", deptCount, "companyCount", companyCount).toString());
            return new ApplyResult(String.valueOf(roleId), appliedDataScope,
                    menuCount == null ? 0 : menuCount.intValue(),
                    deptCount == null ? 0 : deptCount.intValue(),
                    companyCount == null ? 0 : companyCount.intValue());
        });
    }

    public PageResult<ChangeView> changes(Long requestedTenantId, String targetType, long page, long size) {
        return inTenant(requestedTenantId, () -> {
            long tenantId = TenantContext.getOrDefault();
            long cur = Math.max(1, page);
            long sz = size <= 0 ? 20 : Math.min(size, 200);
            List<Object> args = new ArrayList<>();
            args.add(tenantId);
            StringBuilder where = new StringBuilder(" WHERE tenant_id = ? ");
            if (StringUtils.hasText(targetType)) {
                where.append(" AND target_type = ?");
                args.add(targetType.trim());
            }
            Long total = jdbc.queryForObject("SELECT COUNT(*) FROM sys_permission_change" + where,
                    Long.class, args.toArray());
            List<Object> pArgs = new ArrayList<>(args);
            pArgs.add(sz);
            pArgs.add((cur - 1) * sz);
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT * FROM sys_permission_change" + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                    pArgs.toArray());
            List<ChangeView> views = rows.stream().map(r -> new ChangeView(
                    str(r.get("id")), str(r.get("target_type")), str(r.get("target_id")),
                    str(r.get("actor_id")), str(r.get("action")), str(r.get("before_json")), str(r.get("after_json")),
                    str(r.get("ip")), str(r.get("ua")),
                    r.get("created_at") == null ? "" : LocalDateTime.parse(
                            r.get("created_at").toString().replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                            .format(FMT))).toList();
            return new PageResult<>(views, total == null ? 0 : total, cur, sz);
        });
    }

    private List<Long> resolveMenuIds(String value) {
        Set<Long> ids = new LinkedHashSet<>();
        if (value.matches("\\d+")) {
            Long id = Long.valueOf(value);
            SysMenu menu = menuMapper.selectById(id);
            if (menu == null) {
                throw BizException.badRequest("菜单不存在或已删除：" + value);
            }
            ids.add(id);
        } else {
            List<SysMenu> matched = menuMapper.selectList(
                    Wrappers.<SysMenu>lambdaQuery().eq(SysMenu::getPermission, value));
            if (matched.isEmpty()) {
                throw BizException.badRequest("未找到权限码对应的菜单或按钮：" + value);
            }
            matched.forEach(m -> ids.add(m.getId()));
        }
        return new ArrayList<>(ids);
    }

    private Map<String, Object> snapshotRole(long roleId, long tenantId) {
        return Map.of("roleId", roleId, "tenantId", tenantId,
                "menuCount", jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu WHERE role_id = ? AND tenant_id = ?",
                        Long.class, roleId, tenantId));
    }

    private View requireTemplate(long id) {
        long tenantId = TenantContext.getOrDefault();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, code, name, scope_type, status, remark, created_at FROM sys_permission_template "
                        + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL", id, tenantId);
        if (rows.isEmpty()) {
            throw BizException.notFound("权限模板不存在");
        }
        Map<String, Object> r = rows.get(0);
        return new View(str(r.get("id")), str(r.get("code")), str(r.get("name")), str(r.get("scope_type")),
                ((Number) r.get("status")).intValue(), str(r.get("remark")), itemsOf(id, tenantId), str(r.get("created_at")));
    }

    private List<Item> itemsOf(long templateId, long tenantId) {
        return jdbc.queryForList("SELECT item_type, item_value FROM sys_permission_template_item "
                                + "WHERE template_id = ? AND tenant_id = ? ORDER BY id", templateId, tenantId)
                .stream().map(m -> new Item(str(m.get("item_type")), str(m.get("item_value")))).toList();
    }

    private void replaceItems(long templateId, long tenantId, List<Item> items) {
        for (Item item : items) {
            if (item.itemValue() == null || item.itemValue().isBlank()) {
                continue;
            }
            jdbc.update("INSERT INTO sys_permission_template_item (id, tenant_id, template_id, item_type, item_value) "
                            + "VALUES (?, ?, ?, ?, ?)", IdWorker.getId(), tenantId, templateId,
                    item.itemType(), item.itemValue().trim());
        }
    }

    private void validateItems(List<Item> items) {
        if (items == null || items.stream().allMatch(i -> i.itemValue() == null || i.itemValue().isBlank())) {
            throw BizException.badRequest("至少需要一个有效权限项");
        }
        for (Item item : items) {
            if (!ITEM_TYPES.contains(item.itemType())) {
                throw BizException.badRequest("权限项类型不合法：" + item.itemType());
            }
        }
    }

    private static long parseNumericId(String val, String label) {
        try {
            return Long.parseLong(val);
        } catch (NumberFormatException e) {
            throw BizException.badRequest(label + " ID 必须为数字：" + val);
        }
    }

    private void recordChange(long tenantId, String targetType, String targetId, String action,
                              String before, String after) {
        Long actorId = CurrentUser.get() != null ? CurrentUser.get().id() : null;
        jdbc.update("""
                INSERT INTO sys_permission_change
                (id, tenant_id, target_type, target_id, actor_id, action, before_json, after_json)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, IdWorker.getId(), tenantId, targetType, targetId, actorId, action,
                before == null ? null : truncate(before, 4000),
                after == null ? null : truncate(after, 4000));
    }

    private String payloadSummary(Payload p) {
        return Map.of("code", p.code(), "name", p.name(), "status", String.valueOf(p.status()),
                "itemCount", String.valueOf(p.items() == null ? 0 : p.items().size())).toString();
    }

    private <T> T inTenant(Long requestedTenantId, Supplier<T> action) {
        Long previous = TenantContext.get();
        long current = TenantContext.getOrDefault();
        boolean switchTenant = requestedTenantId != null && requestedTenantId != current;
        if (switchTenant) {
            boolean superUser = CurrentUser.get() != null && CurrentUser.get().roles() != null
                    && CurrentUser.get().roles().contains("R_SUPER");
            if (!superUser || current != TenantContext.DEFAULT_TENANT_ID) {
                throw new BizException(ErrorCode.FORBIDDEN, "无权跨租户管理权限模板");
            }
            TenantContext.set(requestedTenantId);
        }
        try {
            return action.get();
        } finally {
            if (previous != null) {
                TenantContext.set(previous);
            } else {
                TenantContext.clear();
            }
        }
    }

    private static String str(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof java.sql.Timestamp ts) {
            return LocalDateTime.ofInstant(ts.toInstant(), java.time.ZoneId.systemDefault()).format(FMT);
        }
        if (o instanceof LocalDateTime ldt) {
            return ldt.format(FMT);
        }
        return Objects.toString(o, null);
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
