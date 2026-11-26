package com.huagong.erp.platform.menu.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.menu.dto.MenuNode;
import com.huagong.erp.platform.menu.dto.MenuRequest;
import com.huagong.erp.platform.menu.entity.SysMenu;
import com.huagong.erp.platform.menu.mapper.SysMenuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class MenuService {

    private final SysMenuMapper menuMapper;

    public List<MenuNode> tree() {
        List<SysMenu> all = menuMapper.selectList(Wrappers.<SysMenu>lambdaQuery()
                .orderByAsc(SysMenu::getSort)
                .orderByAsc(SysMenu::getId));
        return buildChildren(0L, all);
    }

    @Transactional
    public Long create(MenuRequest request) {
        ensureRouteNameUnique(request.routeName(), null);
        validateParent(request.parentId(), null);
        SysMenu menu = new SysMenu();
        apply(menu, request);
        menuMapper.insert(menu);
        return menu.getId();
    }

    @Transactional
    public void update(Long id, MenuRequest request) {
        SysMenu menu = requireMenu(id);
        ensureRouteNameUnique(request.routeName(), id);
        validateParent(request.parentId(), id);
        apply(menu, request);
        menuMapper.updateById(menu);
    }

    @Transactional
    public void delete(Long id) {
        requireMenu(id);
        Long children = menuMapper.selectCount(Wrappers.<SysMenu>lambdaQuery().eq(SysMenu::getParentId, id));
        if (children != null && children > 0) {
            throw BizException.conflict("存在下级菜单，不能删除");
        }
        menuMapper.deleteById(id);
    }

    private SysMenu requireMenu(Long id) {
        SysMenu menu = menuMapper.selectById(id);
        if (menu == null) {
            throw BizException.notFound("菜单不存在");
        }
        return menu;
    }

    private void ensureRouteNameUnique(String routeName, Long excludeId) {
        Long count = menuMapper.selectCount(Wrappers.<SysMenu>lambdaQuery()
                .eq(SysMenu::getRouteName, routeName)
                .ne(excludeId != null, SysMenu::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("路由名已存在");
        }
    }

    private void validateParent(Long parentId, Long menuId) {
        if (parentId == null || parentId == 0) {
            return;
        }
        SysMenu parent = menuMapper.selectById(parentId);
        if (parent == null) {
            throw BizException.badRequest("上级菜单不存在");
        }
        if ("F".equals(parent.getType())) {
            throw BizException.badRequest("按钮不能作为上级菜单");
        }
        if (menuId != null && (parentId.equals(menuId) || isDescendant(menuId, parentId))) {
            throw BizException.conflict("不能把菜单移动到自己的下级");
        }
    }

    private boolean isDescendant(Long menuId, Long candidateParentId) {
        Long current = candidateParentId;
        int guard = 0;
        while (current != null && current != 0 && guard++ < 100) {
            if (current.equals(menuId)) {
                return true;
            }
            SysMenu parent = menuMapper.selectById(current);
            current = parent == null ? 0L : parent.getParentId();
        }
        return false;
    }

    private void apply(SysMenu menu, MenuRequest request) {
        menu.setParentId(request.parentId() == null ? 0L : request.parentId());
        menu.setRouteName(request.routeName());
        menu.setTitle(request.title());
        menu.setType(request.type());
        menu.setPath(request.path() == null ? "" : request.path());
        menu.setComponent(request.component() == null ? "" : request.component());
        menu.setRedirect(request.redirect());
        menu.setPermission(request.permission());
        menu.setIcon(request.icon());
        menu.setSort(request.sort() == null ? 0 : request.sort());
        menu.setVisible(request.visible() == null ? 1 : request.visible());
        menu.setKeepAlive(request.keepAlive() == null ? 1 : request.keepAlive());
        menu.setConstant(request.constant() == null ? 0 : request.constant());
        menu.setStatus(request.status() == null ? 1 : request.status());
    }

    private List<MenuNode> buildChildren(Long parentId, List<SysMenu> all) {
        return all.stream()
                .filter(menu -> Objects.equals(menu.getParentId(), parentId))
                .map(menu -> new MenuNode(
                        menu.getId(), menu.getParentId(), menu.getRouteName(), menu.getTitle(),
                        menu.getType(), menu.getPath(), menu.getComponent(), menu.getRedirect(),
                        menu.getPermission(), menu.getIcon(), menu.getSort(), menu.getVisible(),
                        menu.getKeepAlive(), menu.getConstant(), menu.getStatus(),
                        buildChildren(menu.getId(), all)))
                .toList();
    }
}
