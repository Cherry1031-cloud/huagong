package com.huagong.erp.gateway;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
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
import java.util.concurrent.ConcurrentHashMap;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class JwtGatewayFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtGatewayFilter.class);
    private static final String SESSION_PREFIX = "huagong:session:";

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/v1/route/getConstantRoutes",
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
    private final boolean sessionCheckEnabled;
    private final boolean strictSid;
    private final boolean failOpen;
    private final long cacheMs;
    private final ReactiveStringRedisTemplate redis;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public JwtGatewayFilter(
            GatewayProperties properties,
            ReactiveStringRedisTemplate redis,
            @Value("${gateway.session-check.enabled:false}") boolean sessionCheckEnabled,
            @Value("${gateway.session-check.strict-sid:false}") boolean strictSid,
            @Value("${gateway.session-check.fail-open:false}") boolean failOpen,
            @Value("${gateway.session-check.cache-ms:1000}") long cacheMs) {
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(properties.jwtSecret().getBytes(StandardCharsets.UTF_8));
        this.redis = redis;
        this.sessionCheckEnabled = sessionCheckEnabled;
        this.strictSid = strictSid;
        this.failOpen = failOpen;
        this.cacheMs = Math.max(cacheMs, 0);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (org.springframework.http.HttpMethod.OPTIONS.equals(
                exchange.getRequest().getMethod())) {
            return chain.filter(exchange);
        }
        String path = exchange.getRequest().getURI().getPath();
        if (path.equals("/internal") || path.startsWith("/internal/")) {
            return writeError(exchange, HttpStatus.NOT_FOUND, "A0404", "资源不存在");
        }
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
        return sessionAllowed(claims)
                .flatMap(allowed -> allowed
                        ? chain.filter(withTenantHeaders(exchange, claims))
                        : sessionInvalid(exchange))
                .onErrorResume(SessionCheckUnavailableException.class, ex -> {
                    log.warn("session check unavailable: {}", ex.getMessage());
                    return sessionUnavailable(exchange);
                });
    }

    private Mono<Boolean> sessionAllowed(Claims claims) {
        if (!sessionCheckEnabled) {
            return Mono.just(true);
        }
        String sessionId = claims.get("sid", String.class);
        if (sessionId == null || sessionId.isBlank()) {
            return strictSid ? Mono.just(false) : Mono.just(true);
        }
        Object tenant = claims.get("tenantId");
        long tenantId = tenant instanceof Number number ? number.longValue() : -1L;
        if (tenantId <= 0) {
            return Mono.just(false);
        }
        String key = SESSION_PREFIX + tenantId + ":" + sessionId;
        long now = System.currentTimeMillis();
        if (cacheMs > 0) {
            CacheEntry entry = cache.get(key);
            if (entry != null && entry.expiresAt() > now) {
                return Mono.just(entry.present());
            }
        }
        return redis.hasKey(key)
                .doOnNext(present -> {
                    if (cacheMs > 0) {
                        cache.put(key, new CacheEntry(present, System.currentTimeMillis() + cacheMs));
                    }
                })
                .onErrorResume(ex -> failOpen ? Mono.just(true)
                        : Mono.error(new SessionCheckUnavailableException(ex)));
    }

    private ServerWebExchange withTenantHeaders(ServerWebExchange exchange, Claims claims) {
        Object tenantId = claims.get("tenantId");
        String tenantCode = claims.get("tenantCode", String.class);
        String isolationMode = claims.get("isolationMode", String.class);
        Object roles = claims.get("roles");
        return exchange.mutate()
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
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        return writeError(exchange, HttpStatus.UNAUTHORIZED,
                "A0403", "未登录或登录已失效");
    }

    private Mono<Void> sessionInvalid(ServerWebExchange exchange) {
        return writeError(exchange, HttpStatus.UNAUTHORIZED,
                "A0403", "会话已失效，请重新登录");
    }

    private Mono<Void> sessionUnavailable(ServerWebExchange exchange) {
        return writeError(exchange, HttpStatus.SERVICE_UNAVAILABLE,
                "8888", "会话校验服务不可用");
    }

    private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status,
                                  String code, String message) {
        byte[] body = ("{\"code\":\"" + code + "\",\"msg\":\"" + message + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return exchange.getResponse().writeWith(
                Mono.just(exchange.getResponse().bufferFactory().wrap(body)));
    }

    private record CacheEntry(boolean present, long expiresAt) {
    }

    private static final class SessionCheckUnavailableException extends RuntimeException {
        SessionCheckUnavailableException(Throwable cause) {
            super(cause);
        }
    }
}
