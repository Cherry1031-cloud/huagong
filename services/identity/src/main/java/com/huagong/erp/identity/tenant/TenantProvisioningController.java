package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.auth.ApiResult;
import com.huagong.erp.identity.auth.AuthErrorCodes;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.function.Supplier;

/**
 * Internal tenant schema lifecycle API. All operations are gated by
 * X-Internal-Token and by {@code identity.provisioning.enabled}; the switch
 * defaults to false so production keeps creating SHARED tenants.
 */
@RestController
@RequestMapping("/internal/tenants")
public class TenantProvisioningController {

    private final TenantProvisioningService provisioningService;
    private final TenantSchemaBackupService backupService;
    private final InternalTokenGuard tokenGuard;

    public TenantProvisioningController(TenantProvisioningService provisioningService,
                                        TenantSchemaBackupService backupService,
                                        InternalTokenGuard tokenGuard) {
        this.provisioningService = provisioningService;
        this.backupService = backupService;
        this.tokenGuard = tokenGuard;
    }

    @PostMapping("/provision")
    public Mono<ApiResult<?>> provision(
            @Valid @RequestBody ProvisionTenantRequest request,
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            ServerHttpResponse response) {
        if (!authorized(token, response)) {
            return Mono.just(unauthorized());
        }
        return blocking(() -> ApiResult.success(provisioningService.provision(request)));
    }

    @GetMapping("/{code}/backups")
    public Mono<ApiResult<?>> backups(
            @PathVariable String code,
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            ServerHttpResponse response) {
        if (!authorized(token, response)) {
            return Mono.just(unauthorized());
        }
        return blocking(() -> ApiResult.success(backupService.list(code)));
    }

    @PostMapping("/{code}/backup")
    public Mono<ApiResult<?>> backup(
            @PathVariable String code,
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            ServerHttpResponse response) {
        if (!authorized(token, response)) {
            return Mono.just(unauthorized());
        }
        return blocking(() -> ApiResult.success(backupService.backup(code)));
    }

    @PostMapping("/{code}/restore")
    public Mono<ApiResult<?>> restore(
            @PathVariable String code,
            @Valid @RequestBody RestoreBackupRequest request,
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            ServerHttpResponse response) {
        if (!authorized(token, response)) {
            return Mono.just(unauthorized());
        }
        return blocking(() -> ApiResult.success(
                backupService.restore(code, request.backup())));
    }

    private boolean authorized(String token, ServerHttpResponse response) {
        if (tokenGuard.isValid(token)) {
            return true;
        }
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
    }

    private static ApiResult<Void> unauthorized() {
        return ApiResult.fail(AuthErrorCodes.FORBIDDEN, "invalid internal token");
    }

    private static <T> Mono<T> blocking(Supplier<T> supplier) {
        return Mono.fromSupplier(supplier).subscribeOn(Schedulers.boundedElastic());
    }
}
