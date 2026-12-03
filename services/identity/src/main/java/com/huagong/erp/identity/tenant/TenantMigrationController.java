package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.auth.ApiResult;
import com.huagong.erp.identity.auth.AuthErrorCodes;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.function.Supplier;

/**
 * Internal migration/admin API. Every endpoint requires X-Internal-Token and
 * is outside the gateway's public route set.
 */
@RestController
@RequestMapping("/internal/tenants")
public class TenantMigrationController {

    private final TenantUpgradeService upgradeService;
    private final TenantSharedMigrationService sharedMigrationService;
    private final InternalTokenGuard tokenGuard;

    public TenantMigrationController(TenantUpgradeService upgradeService,
                                     TenantSharedMigrationService sharedMigrationService,
                                     InternalTokenGuard tokenGuard) {
        this.upgradeService = upgradeService;
        this.sharedMigrationService = sharedMigrationService;
        this.tokenGuard = tokenGuard;
    }

    @GetMapping("/migrations")
    public Mono<ApiResult<?>> statuses(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            ServerHttpResponse response) {
        if (!authorized(token, response)) {
            return Mono.just(unauthorized());
        }
        return blocking(() -> ApiResult.success(upgradeService.statuses()));
    }

    @GetMapping("/{code}/migration")
    public Mono<ApiResult<?>> status(
            @PathVariable String code,
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            ServerHttpResponse response) {
        if (!authorized(token, response)) {
            return Mono.just(unauthorized());
        }
        return blocking(() -> ApiResult.success(upgradeService.status(code)));
    }

    @PostMapping("/{code}/upgrade")
    public Mono<ApiResult<?>> upgradeOne(
            @PathVariable String code,
            @RequestParam(name = "repair", defaultValue = "false") boolean repair,
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            ServerHttpResponse response) {
        if (!authorized(token, response)) {
            return Mono.just(unauthorized());
        }
        return blocking(() -> ApiResult.success(upgradeService.upgradeOne(code, repair)));
    }

    @PostMapping("/upgrade")
    public Mono<ApiResult<?>> upgradeAll(
            @RequestParam(name = "codes", required = false) List<String> codes,
            @RequestParam(name = "repair", defaultValue = "false") boolean repair,
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            ServerHttpResponse response) {
        if (!authorized(token, response)) {
            return Mono.just(unauthorized());
        }
        return blocking(() -> ApiResult.success(upgradeService.upgradeAll(codes, repair)));
    }

    @PostMapping("/{code}/shared-migration")
    public Mono<ApiResult<?>> sharedMigration(
            @PathVariable String code,
            @RequestBody(required = false) SharedMigrationRequest request,
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            ServerHttpResponse response) {
        if (!authorized(token, response)) {
            return Mono.just(unauthorized());
        }
        boolean dryRun = request == null || request.dryRunOrDefault();
        return blocking(() -> ApiResult.success(dryRun
                ? sharedMigrationService.dryRun(code)
                : sharedMigrationService.apply(code)));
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
