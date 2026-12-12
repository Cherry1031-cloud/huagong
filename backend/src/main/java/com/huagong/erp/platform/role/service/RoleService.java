package com.huagong.erp.platform.role.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.menu.dto.MenuNode;
import com.huagong.erp.platform.menu.entity.SysMenu;
import com.huagong.erp.platform.menu.mapper.SysMenuMapper;
import com.huagong.erp.platform.role.dto.DataScopeRequest;
import com.huagong.erp.platform.role.dto.IdsRequest;
import com.huagong.erp.platform.role.dto.RoleQuery;
import com.huagong.erp.platform.role.dto.RoleRequest;
import com.huagong.erp.platform.role.dto.RoleView;
import com.huagong.erp.platform.role.entity.SysRole;
import com.huagong.erp.platform.role.mapper.SysRoleDeptMapper;
import com.huagong.erp.platform.role.mapper.SysRoleMapper;
import com.huagong.erp.platform.role.mapper.SysRoleMenuMapper;
import com.huagong.erp.platform.user.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoleService {

    private static final String SUPER_ROLE_CODE = "R_SUPER";

    private final SysRoleMapper roleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysRoleDeptMapper roleDeptMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysMenuMapper menuMapper;
    private final JdbcTemplate jdbc;

    public PageResult<SysRole> page(RoleQuery query) {
        var wrapper = Wrappers.<SysRole>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysRole::getCode, keyword).or().like(SysRole::getName, keyword));
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysRole::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(SysRole::getSort).orderByAsc(SysRole::getId);

        Page<SysRole> page = roleMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<SysRole> all() {
        return roleMapper.selectList(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getStatus, 1)
                .orderByAsc(SysRole::getSort)
                .orderByAsc(SysRole::getId));
    }

    /** Menu tree that the current workspace may assign to one of its roles. */
    public List<MenuNode> assignableMenuTree() {
        boolean platform = TenantContext.getOrDefault() == TenantContext.DEFAULT_TENANT_ID;
        List<SysMenu> menus = menuMapper.selectList(Wrappers.<SysMenu>lambdaQuery()
                        .eq(SysMenu::getStatus, 1)
                        .orderByAsc(SysMenu::getSort)
                        .orderByAsc(SysMenu::getId))
                .stream()
                .filter(menu -> platform || !Integer.valueOf(1).equals(menu.getPlatformOnly()))
                .toList();
        return buildMenuChildren(0L, menus);
    }

    private List<MenuNode> buildMenuChildren(Long parentId, List<SysMenu> all) {
        return all.stream()
                .filter(menu -> Objects.equals(menu.getParentId(), parentId))
                .map(menu -> new MenuNode(
                        menu.getId(), menu.getParentId(), menu.getRouteName(), menu.getTitle(),
                        menu.getType(), menu.getPath(), menu.getComponent(), menu.getRedirect(),
                        menu.getPermission(), menu.getIcon(), menu.getSort(), menu.getVisible(),
                        menu.getKeepAlive(), menu.getConstant(), menu.getStatus(),
                        buildMenuChildren(menu.getId(), all)))
                .toList();
    }

    public RoleView view(Long id) {
        SysRole role = requireRole(id);
        return new RoleView(
                role.getId(), role.getCode(), role.getName(), role.getDataScope(),
                role.getSort(), role.getStatus(), role.getRemark(),
                roleMenuMapper.selectMenuIds(id),
                roleDeptMapper.selectDeptIds(id),
                jdbc.queryForList("""
                        SELECT company_id FROM sys_role_company
                        WHERE tenant_id = ? AND role_id = ? ORDER BY company_id
                        """, Long.class, TenantContext.getOrDefault(), id));
    }

    @Transactional
    public Long create(RoleRequest request) {
        ensureCodeUnique(request.code(), null);
        SysRole role = new SysRole();
        apply(role, request);
        roleMapper.insert(role);
        return role.getId();
    }

    @Transactional
    public void update(Long id, RoleRequest request) {
        SysRole role = requireRole(id);
        if (SUPER_ROLE_CODE.equals(role.getCode())) {
            throw BizException.conflict("超级管理员角色不能修改");
        }
        ensureCodeUnique(request.code(), id);
        apply(role, request);
        roleMapper.updateById(role);
    }

    @Transactional
    public void delete(Long id) {
        SysRole role = requireRole(id);
        if (SUPER_ROLE_CODE.equals(role.getCode())) {
            throw BizException.conflict("超级管理员角色不能删除");
        }
        Integer users = userRoleMapper.countByRoleId(id);
        if (users != null && users > 0) {
            throw BizException.conflict("角色已分配给用户，不能删除");
        }
        roleMapper.deleteById(id);
        roleMenuMapper.deleteByRoleId(id);
        roleDeptMapper.deleteByRoleId(id);
        jdbc.update("DELETE FROM sys_role_company WHERE tenant_id = ? AND role_id = ?",
                TenantContext.getOrDefault(), id);
    }

    @Transactional
    public void assignMenus(Long id, IdsRequest request) {
        requireRole(id);
        List<Long> requested = request.ids().stream().filter(Objects::nonNull).distinct().toList();
        List<SysMenu> menus = menuMapper.selectList(Wrappers.<SysMenu>lambdaQuery());
        Map<Long, SysMenu> byId = menus.stream()
                .collect(Collectors.toMap(SysMenu::getId, Function.identity()));
        if (!requested.isEmpty() && requested.stream().anyMatch(menuId -> !byId.containsKey(menuId))) {
            throw BizException.badRequest("存在无效的菜单");
        }
        boolean platform = TenantContext.getOrDefault() == TenantContext.DEFAULT_TENANT_ID;
        if (!platform && requested.stream()
                .map(byId::get)
                .anyMatch(menu -> Integer.valueOf(1).equals(menu.getPlatformOnly()))) {
            throw BizException.badRequest("存在平台专属菜单");
        }

        // A checked child always needs its parent route; the tree UI only
        // reports fully-checked nodes, so expand the ancestor chain here.
        Set<Long> expanded = new LinkedHashSet<>();
        for (Long menuId : requested) {
            SysMenu menu = byId.get(menuId);
            while (menu != null && expanded.add(menu.getId())) {
                Long parentId = menu.getParentId();
                menu = parentId == null || parentId == 0L ? null : byId.get(parentId);
            }
        }
        roleMenuMapper.deleteByRoleId(id);
        for (Long menuId : expanded) {
            roleMenuMapper.insert(id, menuId);
        }
    }

    @Transactional
    public void assignDataScope(Long id, DataScopeRequest request) {
        SysRole role = requireRole(id);
        role.setDataScope(request.dataScope());
        roleMapper.updateById(role);

        roleDeptMapper.deleteByRoleId(id);
        if ("CUSTOM".equals(request.dataScope()) && request.deptIds() != null) {
            request.deptIds().stream().filter(Objects::nonNull).distinct()
                    .forEach(deptId -> roleDeptMapper.insert(id, deptId));
        }
    }

    /** Empty list removes the role's company restriction. */
    @Transactional
    public void assignCompanies(Long id, IdsRequest request) {
        requireRole(id);
        Long tenantId = TenantContext.getOrDefault();
        List<Long> companyIds = request.ids().stream().filter(Objects::nonNull)
                .distinct().toList();
        if (!companyIds.isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(companyIds.size(), "?"));
            List<Object> args = new ArrayList<>();
            args.add(tenantId);
            args.addAll(companyIds);
            Integer valid = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_company WHERE tenant_id = ? AND id IN ("
                            + placeholders + ") AND deleted_at IS NULL",
                    Integer.class, args.toArray());
            if (valid == null || valid != companyIds.size()) {
                throw BizException.badRequest("存在无效的公司");
            }
        }
        jdbc.update("DELETE FROM sys_role_company WHERE tenant_id = ? AND role_id = ?",
                tenantId, id);
        for (Long companyId : companyIds) {
            jdbc.update("INSERT INTO sys_role_company (tenant_id, role_id, company_id)"
                    + " VALUES (?, ?, ?)", tenantId, id, companyId);
        }
    }

    private SysRole requireRole(Long id) {
        SysRole role = roleMapper.selectById(id);
        if (role == null) {
            throw BizException.notFound("角色不存在");
        }
        return role;
    }

    private void ensureCodeUnique(String code, Long excludeId) {
        Long count = roleMapper.selectCount(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getCode, code)
                .ne(excludeId != null, SysRole::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("角色编码已存在");
        }
    }

    private void apply(SysRole role, RoleRequest request) {
        role.setCode(request.code());
        role.setName(request.name());
        role.setDataScope(request.dataScope());
        role.setSort(request.sort() == null ? 0 : request.sort());
        role.setStatus(request.status() == null ? 1 : request.status());
        role.setRemark(request.remark());
    }
}
