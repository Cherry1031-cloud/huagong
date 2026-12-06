package com.huagong.erp.gateway;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class JwtGatewayFilter implements WebFilter {

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/v1/auth/login",
            "/api/v1/auth/mfa/verify",
            "/api/v1/auth/refreshToken",
            "/api/v1/auth/webauthn/login",
            "/api/v1/auth/webauthn/login/options"
    );
    private static final List<String> PUBLIC_PREFIXES = List.of(
            "/api/v1/public/",
            "/api/open/",
            "/actuator/"
    );

    private final GatewayProperties properties;
    private final SecretKey key;

    public JwtGatewayFilter(GatewayProperties properties) {
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(properties.jwtSecret().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (path.equals("/actuator/health")
                || PUBLIC_PATHS.contains(path)
                || PUBLIC_PREFIXES.stream().anyMatch(path::startsWith)) {
            return chain.filter(exchange);
        }
        String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return unauthorized(exchange);
        }
        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(authorization.substring(7)).getPayload();
        } catch (Exception ex) {
            return unauthorized(exchange);
        }
        Object tenantId = claims.get("tenantId");
        String tenantCode = claims.get("tenantCode", String.class);
        String isolationMode = claims.get("isolationMode", String.class);
        Object roles = claims.get("roles");
        ServerWebExchange mutated = exchange.mutate()
                .request(builder -> builder.headers(headers -> {
                    if (tenantId != null) {
                        headers.set("X-Tenant-Id", String.valueOf(tenantId));
                    }
                    if (tenantCode != null) {
                        headers.set("X-Tenant-Code", tenantCode);
                    }
                    if (isolationMode != null) {
                        headers.set("X-Tenant-Isolation", isolationMode);
                    }
                    if (claims.getSubject() != null) {
                        headers.set("X-User-Id", claims.getSubject());
                    }
                    if (roles instanceof java.util.List<?> list) {
                        headers.set("X-User-Roles", list.stream()
                                .map(String::valueOf)
                                .collect(java.util.stream.Collectors.joining(",")));
                    }
                }))
                .build();
        return chain.filter(mutated);
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        byte[] body = "{\"code\":\"A0403\",\"msg\":\"未登录或登录已失效\"}"
                .getBytes(StandardCharsets.UTF_8);
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return exchange.getResponse().writeWith(
                Mono.just(exchange.getResponse().bufferFactory().wrap(body)));
    }
}
