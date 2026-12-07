package com.huagong.erp.identity.auth;

import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/system/roles")
public class RoleAdminController {

    private final SessionAuthorizationService authorization;
    private final RoleAdminService service;
    private final PermissionChangeService changes;

    public RoleAdminController(SessionAuthorizationService authorization,
                               RoleAdminService service,
                               PermissionChangeService changes) {
        this.authorization = authorization;
        this.service = service;
        this.changes = changes;
    }

    @GetMapping
    public ApiResult<RoleAdminDtos.RolePage> page(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(required = false) Long tenantId,
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        return ApiResult.success(service.page(
                authorization.resolveTenant(actor, tenantId), current, size, keyword, status));
    }

    @GetMapping("/all")
    public ApiResult<List<RoleAdminDtos.RoleRecord>> all(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(required = false) Long tenantId) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        return ApiResult.success(service.all(authorization.resolveTenant(actor, tenantId)));
    }

    @GetMapping("/menu-tree")
    public ApiResult<List<RoleAdminDtos.MenuNode>> menuTree(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(required = false) Long tenantId) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        return ApiResult.success(service.menuTree(
                authorization.resolveTenant(actor, tenantId)));
    }

    @GetMapping("/{id}")
    public ApiResult<RoleAdminDtos.RoleView> view(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        return ApiResult.success(service.view(
                authorization.resolveTenant(actor, tenantId), id));
    }

    @PostMapping
    public ApiResult<String> create(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(required = false) Long tenantId,
            @Valid @RequestBody RoleAdminDtos.RoleRequest request,
            ServerHttpRequest httpRequest) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        long id = service.create(scope, request);
        ClientInfo client = ClientInfo.from(httpRequest);
        changes.record(scope, "ROLE", String.valueOf(id), actor.userId(),
                PermissionChangeService.ROLE_CREATED, null, service.view(scope, id),
                client.ip(), client.userAgent());
        return ApiResult.success(String.valueOf(id));
    }

    @PutMapping("/{id}")
    public ApiResult<Void> update(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId,
            @Valid @RequestBody RoleAdminDtos.RoleRequest request,
            ServerHttpRequest httpRequest) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        RoleAdminDtos.RoleView before = service.view(scope, id);
        service.update(scope, id, request);
        ClientInfo client = ClientInfo.from(httpRequest);
        changes.record(scope, "ROLE", String.valueOf(id), actor.userId(),
                PermissionChangeService.ROLE_UPDATED, before, service.view(scope, id),
                client.ip(), client.userAgent());
        return ApiResult.success();
    }

    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId,
            ServerHttpRequest httpRequest) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        RoleAdminDtos.RoleView before = service.view(scope, id);
        service.delete(scope, id);
        ClientInfo client = ClientInfo.from(httpRequest);
        changes.record(scope, "ROLE", String.valueOf(id), actor.userId(),
                PermissionChangeService.ROLE_DELETED, before, null,
                client.ip(), client.userAgent());
        return ApiResult.success();
    }

    @PutMapping("/{id}/menus")
    public ApiResult<Void> assignMenus(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId,
            @Valid @RequestBody RoleAdminDtos.IdsRequest request,
            ServerHttpRequest httpRequest) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        RoleAdminDtos.RoleView before = service.view(scope, id);
        service.assignMenus(scope, id, request.ids());
        ClientInfo client = ClientInfo.from(httpRequest);
        changes.record(scope, "ROLE", String.valueOf(id), actor.userId(),
                PermissionChangeService.ROLE_MENUS_ASSIGNED, before, service.view(scope, id),
                client.ip(), client.userAgent());
        return ApiResult.success();
    }

    @PutMapping("/{id}/data-scope")
    public ApiResult<Void> assignDataScope(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId,
            @Valid @RequestBody RoleAdminDtos.DataScopeRequest request,
            ServerHttpRequest httpRequest) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        RoleAdminDtos.RoleView before = service.view(scope, id);
        service.assignDataScope(scope, id, request.dataScope(), request.deptIds());
        ClientInfo client = ClientInfo.from(httpRequest);
        changes.record(scope, "ROLE", String.valueOf(id), actor.userId(),
                PermissionChangeService.ROLE_DATA_SCOPE_ASSIGNED, before,
                service.view(scope, id), client.ip(), client.userAgent());
        return ApiResult.success();
    }

    @PutMapping("/{id}/companies")
    public ApiResult<Void> assignCompanies(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId,
            @Valid @RequestBody RoleAdminDtos.IdsRequest request,
            ServerHttpRequest httpRequest) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        RoleAdminDtos.RoleView before = service.view(scope, id);
        service.assignCompanies(scope, id, request.ids());
        ClientInfo client = ClientInfo.from(httpRequest);
        changes.record(scope, "ROLE", String.valueOf(id), actor.userId(),
                PermissionChangeService.ROLE_COMPANIES_ASSIGNED, before,
                service.view(scope, id), client.ip(), client.userAgent());
        return ApiResult.success();
    }

    @GetMapping("/users/{userId}")
    public ApiResult<List<String>> userRoles(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long userId,
            @RequestParam(required = false) Long tenantId) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        List<String> roles = service.userRoleIds(
                        authorization.resolveTenant(actor, tenantId), userId).stream()
                .map(String::valueOf).toList();
        return ApiResult.success(roles);
    }

    @PutMapping("/users/{userId}")
    public ApiResult<Void> assignUserRoles(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long userId,
            @RequestParam(required = false) Long tenantId,
            @Valid @RequestBody RoleAdminDtos.UserRolesRequest request,
            ServerHttpRequest httpRequest) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        List<String> before = service.userRoleIds(scope, userId).stream()
                .map(String::valueOf).toList();
        service.assignUserRoles(scope, userId, request.roleIds());
        List<String> after = service.userRoleIds(scope, userId).stream()
                .map(String::valueOf).toList();
        ClientInfo client = ClientInfo.from(httpRequest);
        changes.record(scope, "USER", String.valueOf(userId), actor.userId(),
                PermissionChangeService.USER_ROLES_ASSIGNED,
                Map.of("roleIds", before), Map.of("roleIds", after),
                client.ip(), client.userAgent());
        return ApiResult.success();
    }

    private SessionAuthorizationService.Actor manageActor(String authorizationHeader) {
        SessionAuthorizationService.Actor actor =
                authorization.resolveActor(authorizationHeader);
        if (!authorization.canManagePermissions(actor)) {
            throw AuthException.forbidden("无权限管理角色");
        }
        return actor;
    }
}
