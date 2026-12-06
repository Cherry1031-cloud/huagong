package com.huagong.erp.common.migration;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.ErrorCodes;
import com.huagong.erp.common.tenant.TenantHeaders;
import com.huagong.erp.common.web.InternalTokenGuard;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal per-service tenant-schema lifecycle API. Every call needs the
 * internal token plus tenant headers. `upgrade` defaults to a dry-run.
 */
@RestController
@RequestMapping("/internal/service-migration")
public class ServiceMigrationController {

    private final ServiceMigrationService service;
    private final InternalTokenGuard tokenGuard;

    public ServiceMigrationController(ServiceMigrationService service,
                                      InternalTokenGuard tokenGuard) {
        this.service = service;
        this.tokenGuard = tokenGuard;
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResult<?>> status(
            @RequestHeader(value = TenantHeaders.TENANT_ID, required = false) Long tenantId,
            @RequestHeader(value = TenantHeaders.ISOLATION, required = false) String isolation,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return unauthorized();
        }
        return ok(service.status(requireTenant(tenantId), isolation));
    }

    @PostMapping("/upgrade")
    public ResponseEntity<ApiResult<?>> upgrade(
            @RequestHeader(value = TenantHeaders.TENANT_ID, required = false) Long tenantId,
            @RequestHeader(value = TenantHeaders.ISOLATION, required = false) String isolation,
            @RequestParam(name = "apply", defaultValue = "false") boolean apply,
            @RequestParam(name = "repair", defaultValue = "false") boolean repair,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return unauthorized();
        }
        return ok(service.upgrade(requireTenant(tenantId), isolation, apply, repair));
    }

    @PostMapping("/backup")
    public ResponseEntity<ApiResult<?>> backup(
            @RequestHeader(value = TenantHeaders.TENANT_ID, required = false) Long tenantId,
            @RequestHeader(value = TenantHeaders.ISOLATION, required = false) String isolation,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return unauthorized();
        }
        requireSchema(isolation);
        return ok(service.backup(requireTenant(tenantId)));
    }

    @GetMapping("/backups")
    public ResponseEntity<ApiResult<?>> backups(
            @RequestHeader(value = TenantHeaders.TENANT_ID, required = false) Long tenantId,
            @RequestHeader(value = TenantHeaders.ISOLATION, required = false) String isolation,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return unauthorized();
        }
        requireSchema(isolation);
        return ok(service.backups(requireTenant(tenantId)));
    }

    @PostMapping("/restore")
    public ResponseEntity<ApiResult<?>> restore(
            @RequestHeader(value = TenantHeaders.TENANT_ID, required = false) Long tenantId,
            @RequestHeader(value = TenantHeaders.ISOLATION, required = false) String isolation,
            @RequestBody RestoreRequest request,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return unauthorized();
        }
        requireSchema(isolation);
        service.restore(requireTenant(tenantId), request.backup());
        return ok("restored");
    }

    private static long requireTenant(Long tenantId) {
        if (tenantId == null || tenantId <= 0) {
            throw com.huagong.erp.common.api.BizException.badRequest("缺少 X-Tenant-Id");
        }
        return tenantId;
    }

    private static void requireSchema(String isolation) {
        if (!"SCHEMA".equalsIgnoreCase(isolation)) {
            throw com.huagong.erp.common.api.BizException.conflict("只有 SCHEMA 租户支持服务级 Schema 操作");
        }
    }

    private static ResponseEntity<ApiResult<?>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResult.fail(ErrorCodes.FORBIDDEN, "invalid internal token"));
    }

    private static ResponseEntity<ApiResult<?>> ok(Object data) {
        return ResponseEntity.ok(ApiResult.success(data));
    }

    public record RestoreRequest(String backup) {
    }
}
