package com.huagong.erp.identity.auth;

import com.huagong.erp.identity.auth.dto.LoginRequest;
import com.huagong.erp.identity.auth.dto.LoginResponse;
import com.huagong.erp.identity.auth.dto.MfaVerifyRequest;
import com.huagong.erp.identity.auth.dto.RefreshTokenRequest;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.function.Supplier;

/**
 * Native auth endpoints. Disabled by default so the facade continues proxying
 * to the monolith; enable with {@code identity.native-auth-enabled=true} and
 * then flip the gateway switch. Paths not implemented here (getUserInfo,
 * profile, MFA enrollment, WebAuthn) keep flowing through the facade.
 */
@RestController
@RequestMapping("/api/v1/auth")
@ConditionalOnProperty(name = "identity.native-auth-enabled", havingValue = "true")
public class AuthController {

    private final LoginService loginService;

    public AuthController(LoginService loginService) {
        this.loginService = loginService;
    }

    @PostMapping("/login")
    public Mono<ApiResult<LoginResponse>> login(@Valid @RequestBody LoginRequest request,
                                                ServerHttpRequest httpRequest) {
        ClientInfo client = ClientInfo.from(httpRequest);
        return blocking(() -> ApiResult.success(loginService.login(request, client)));
    }

    @PostMapping("/mfa/verify")
    public Mono<ApiResult<LoginResponse>> verifyMfa(@Valid @RequestBody MfaVerifyRequest request,
                                                    ServerHttpRequest httpRequest) {
        ClientInfo client = ClientInfo.from(httpRequest);
        return blocking(() -> ApiResult.success(loginService.verifyMfa(request, client)));
    }

    @PostMapping("/refreshToken")
    public Mono<ApiResult<LoginResponse>> refresh(@Valid @RequestBody RefreshTokenRequest request,
                                                  ServerHttpRequest httpRequest) {
        ClientInfo client = ClientInfo.from(httpRequest);
        return blocking(() -> ApiResult.success(
                loginService.refresh(request.refreshToken(), client)));
    }

    @PostMapping("/logout")
    public Mono<ApiResult<Void>> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody(required = false) RefreshTokenRequest request,
            ServerHttpRequest httpRequest) {
        String accessToken = bearer(authorization);
        String refreshToken = request == null ? null : request.refreshToken();
        ClientInfo client = ClientInfo.from(httpRequest);
        return blocking(() -> {
            loginService.logout(accessToken, refreshToken, client);
            return ApiResult.<Void>success();
        });
    }

    private static String bearer(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        return authorization.substring(7);
    }

    /**
     * JDBC is blocking; keep it off the event loop.
     */
    private static <T> Mono<T> blocking(Supplier<T> supplier) {
        return Mono.fromSupplier(supplier).subscribeOn(Schedulers.boundedElastic());
    }
}
