package com.huagong.erp.identity.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system/permission-changes")
public class PermissionChangeController {

    private final SessionAuthorizationService authorization;
    private final PermissionChangeService service;

    public PermissionChangeController(SessionAuthorizationService authorization,
                                      PermissionChangeService service) {
        this.authorization = authorization;
        this.service = service;
    }

    @GetMapping
    public ApiResult<PermissionChangeService.PermissionChangePage> list(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(required = false) Long tenantId,
            @RequestParam(required = false) String targetType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        SessionAuthorizationService.Actor actor =
                authorization.resolveActor(authorizationHeader);
        if (!authorization.canManagePermissions(actor)) {
            throw AuthException.forbidden("无权限查看权限变更");
        }
        long scope = authorization.resolveTenant(actor, tenantId);
        return ApiResult.success(service.list(scope, targetType, page, size));
    }
}
