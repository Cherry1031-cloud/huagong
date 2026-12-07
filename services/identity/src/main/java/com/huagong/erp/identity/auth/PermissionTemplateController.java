package com.huagong.erp.identity.auth;

import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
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

@RestController
@RequestMapping("/api/v1/system/permission-templates")
public class PermissionTemplateController {

    private final SessionAuthorizationService authorization;
    private final PermissionTemplateService service;

    public PermissionTemplateController(SessionAuthorizationService authorization,
                                        PermissionTemplateService service) {
        this.authorization = authorization;
        this.service = service;
    }

    @GetMapping
    public ApiResult<List<PermissionTemplateDtos.TemplateView>> list(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(required = false) Long tenantId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        return ApiResult.success(service.list(scope, keyword, status));
    }

    @GetMapping("/{id}")
    public ApiResult<PermissionTemplateDtos.TemplateView> get(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        return ApiResult.success(service.get(
                authorization.resolveTenant(actor, tenantId), id));
    }

    @PostMapping
    public ApiResult<String> create(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(required = false) Long tenantId,
            @Valid @RequestBody PermissionTemplateDtos.TemplateRequest request) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        return ApiResult.success(String.valueOf(service.create(scope, request)));
    }

    @PutMapping("/{id}")
    public ApiResult<Void> update(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId,
            @Valid @RequestBody PermissionTemplateDtos.TemplateRequest request) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        service.update(authorization.resolveTenant(actor, tenantId), id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        service.delete(authorization.resolveTenant(actor, tenantId), id);
        return ApiResult.success();
    }

    @PostMapping("/{id}/apply")
    public ApiResult<PermissionTemplateDtos.ApplyResult> apply(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long id,
            @RequestParam(required = false) Long tenantId,
            @Valid @RequestBody PermissionTemplateDtos.SettleRequest request) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        long scope = authorization.resolveTenant(actor, tenantId);
        return ApiResult.success(service.applyToRole(scope, id, request.roleId()));
    }

    @GetMapping("/roles/{roleId}")
    public ApiResult<PermissionTemplateDtos.RoleTemplateView> roleTemplate(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable long roleId,
            @RequestParam(required = false) Long tenantId) {
        SessionAuthorizationService.Actor actor = manageActor(authorizationHeader);
        return ApiResult.success(service.roleTemplate(
                authorization.resolveTenant(actor, tenantId), roleId));
    }

    private SessionAuthorizationService.Actor manageActor(String authorizationHeader) {
        SessionAuthorizationService.Actor actor =
                authorization.resolveActor(authorizationHeader);
        if (!authorization.canManagePermissions(actor)) {
            throw AuthException.forbidden("无权限管理权限模板");
        }
        return actor;
    }
}
