package com.huagong.erp.platform.route.service;

import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.menu.entity.SysMenu;
import com.huagong.erp.platform.menu.mapper.SysMenuMapper;
import com.huagong.erp.platform.route.dto.UserRouteResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RouteService {

    private static final String SUPER_ROLE = "R_SUPER";
    private static final String BUTTON = "F";

    private final SysMenuMapper menuMapper;

    public List<Map<String, Object>> constantRoutes() {
        return List.of(
                constantRoute("403", "/403", "layout.blank$view.403", "403", false),
                constantRoute("404", "/404", "layout.blank$view.404", "404", false),
                constantRoute("500", "/500", "layout.blank$view.500", "500", false),
                constantRoute("login",
                        "/login/:module(pwd-login|code-login|register|reset-pwd|bind-wechat)?",
                        "layout.blank$view.login", "登录", true));
    }

    public UserRouteResponse userRoutes(LoginUser user) {
        List<SysMenu> menus = loadMenus(user);
        List<Map<String, Object>> routes = buildChildren(0L, menus);
        if (routes.stream().noneMatch(route -> "home".equals(route.get("name")))) {
            Map<String, Object> home = new LinkedHashMap<>();
            home.put("id", "home");
            home.put("name", "home");
            home.put("path", "/home");
            home.put("component", "layout.base$view.home");
            home.put("meta", Map.of(
                    "title", "首页",
                    "icon", "material-symbols:home-outline",
                    "order", 0,
                    "hideInMenu", false,
                    "keepAlive", true,
                    "constant", false));
            routes.add(0, home);
        }
        if (routes.stream().noneMatch(route -> "user-center".equals(route.get("name")))) {
            Map<String, Object> center = new LinkedHashMap<>();
            center.put("id", "user-center");
            center.put("name", "user-center");
            center.put("path", "/user-center");
            center.put("component", "layout.base$view.user-center");
            center.put("meta", Map.of(
                    "title", "个人中心",
                    "icon", "carbon:user-profile",
                    "order", 99,
                    "hideInMenu", true,
                    "keepAlive", true,
                    "constant", false));
            routes.add(center);
        }
        return new UserRouteResponse(routes, firstLeafName(routes));
    }

    public boolean routeExists(LoginUser user, String routeName) {
        return loadMenus(user).stream()
                .anyMatch(menu -> Objects.equals(menu.getRouteName(), routeName));
    }

    private List<SysMenu> loadMenus(LoginUser user) {
        boolean superAdmin = user.roles() != null && user.roles().contains(SUPER_ROLE);
        List<SysMenu> menus = superAdmin
                ? menuMapper.selectAllEnabled()
                : menuMapper.selectByUserId(user.id());
        boolean platform = TenantContext.getOrDefault() == TenantContext.DEFAULT_TENANT_ID;
        Set<Long> hiddenMenuIds = pcHiddenMenuIds(menus, user);
        return menus.stream()
                .filter(menu -> !BUTTON.equals(menu.getType()))
                .filter(menu -> !hiddenMenuIds.contains(menu.getId()))
                .filter(menu -> platform || !Integer.valueOf(1).equals(menu.getPlatformOnly()))
                .collect(Collectors.toList());
    }

    /**
     * Menus hidden from the PC sidebar (and PC route registration) while keeping their API/button
     * permissions intact:
     * 1) Mobile H5 pages (mobile / mobile_*) belong to the phone web shell, not desktop.
     * 2) Plain sales staff (R_SALES without manager/admin roles) do not get the shipping/return
     *    workspace menus; boss, sales manager and warehouse staff keep theirs. Sales draft
     *    permissions from V185 are intentionally preserved.
     */
    private Set<Long> pcHiddenMenuIds(List<SysMenu> menus, LoginUser user) {
        List<String> roles = user.roles() == null ? List.of() : user.roles();
        boolean plainSales = roles.contains("R_SALES") && roles.stream()
                .noneMatch(r -> List.of("R_SALES_MANAGER", "R_ADMIN", "R_SUPER", "R_GROUP").contains(r));
        Set<Long> excluded = menus.stream()
                .filter(menu -> {
                    String name = menu.getRouteName();
                    if ("mobile".equals(name) || (name != null && name.startsWith("mobile_"))) {
                        return true;
                    }
                    return plainSales && ("sales_delivery".equals(name) || "sales_return".equals(name));
                })
                .map(SysMenu::getId)
                .collect(Collectors.toCollection(java.util.HashSet::new));
        boolean changed = true;
        while (changed) {
            changed = false;
            for (SysMenu menu : menus) {
                if (!excluded.contains(menu.getId()) && excluded.contains(menu.getParentId())) {
                    excluded.add(menu.getId());
                    changed = true;
                }
            }
        }
        return excluded;
    }

    private List<Map<String, Object>> buildChildren(Long parentId, List<SysMenu> menus) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (SysMenu menu : menus) {
            if (!Objects.equals(menu.getParentId(), parentId)) {
                continue;
            }
            Map<String, Object> route = new LinkedHashMap<>();
            route.put("id", String.valueOf(menu.getId()));
            route.put("name", menu.getRouteName());
            route.put("path", menu.getPath());
            route.put("component", menu.getComponent());
            if (menu.getRedirect() != null && !menu.getRedirect().isBlank()) {
                route.put("redirect", menu.getRedirect());
            }

            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("title", menu.getTitle());
            if (menu.getIcon() != null && !menu.getIcon().isBlank()) {
                meta.put("icon", menu.getIcon());
            }
            meta.put("order", menu.getSort());
            meta.put("hideInMenu", !Integer.valueOf(1).equals(menu.getVisible()));
            meta.put("keepAlive", Integer.valueOf(1).equals(menu.getKeepAlive()));
            meta.put("constant", Integer.valueOf(1).equals(menu.getConstant()));
            route.put("meta", meta);

            List<Map<String, Object>> children = buildChildren(menu.getId(), menus);
            if (!children.isEmpty()) {
                route.put("children", children);
            }
            result.add(route);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private String firstLeafName(List<Map<String, Object>> routes) {
        for (Map<String, Object> route : routes) {
            Object children = route.get("children");
            if (children instanceof List<?> list && !list.isEmpty()) {
                String childHome = firstLeafName((List<Map<String, Object>>) list);
                if (!"home".equals(childHome)) {
                    return childHome;
                }
            }
            Map<String, Object> meta = (Map<String, Object>) route.get("meta");
            boolean hideInMenu = Boolean.TRUE.equals(meta.get("hideInMenu"));
            if (!hideInMenu) {
                return String.valueOf(route.get("name"));
            }
        }
        return "home";
    }

    private Map<String, Object> constantRoute(String name, String path, String component,
                                              String title, boolean props) {
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("name", name);
        route.put("path", path);
        route.put("component", component);
        if (props) {
            route.put("props", true);
        }
        route.put("meta", Map.of(
                "title", title,
                "constant", true,
                "hideInMenu", true));
        return route;
    }
}
