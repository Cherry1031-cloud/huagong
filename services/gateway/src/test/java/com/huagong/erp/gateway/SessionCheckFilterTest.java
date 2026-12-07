package com.huagong.erp.gateway;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SessionCheckFilterTest {

    private static final String SECRET = "test-secret-at-least-32-bytes-long";
    private static final String UPSTREAM = "http://backend:8080";

    @Test
    void constantRoutesArePublicWithoutAuthorization() {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        JwtGatewayFilter filter = filter(redis, true, false, false, 0);
        AtomicBoolean called = new AtomicBoolean();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/route/getConstantRoutes").build());

        filter.filter(exchange, chain(called)).block();

        assertThat(called).isTrue();
        verifyNoInteractions(redis);
    }

    @Test
    void internalPathsAreNotExposed() {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        JwtGatewayFilter filter = filter(redis, false, false, false, 0);
        AtomicBoolean called = new AtomicBoolean();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/internal/sessions").build());

        filter.filter(exchange, chain(called)).block();

        assertThat(called).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(redis);
    }

    @Test
    void disabledByDefaultDoesNotTouchRedis() {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        JwtGatewayFilter filter = filter(redis, false, false, false, 0);
        AtomicBoolean called = new AtomicBoolean();

        filter.filter(exchange(token("sid-1")), chain(called)).block();

        assertThat(called).isTrue();
        verifyNoInteractions(redis);
    }

    @Test
    void existingSessionIsAllowed() {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        when(redis.hasKey("huagong:session:7:sid-1")).thenReturn(Mono.just(true));
        JwtGatewayFilter filter = filter(redis, true, false, false, 0);
        AtomicBoolean called = new AtomicBoolean();

        filter.filter(exchange(token("sid-1")), chain(called)).block();

        assertThat(called).isTrue();
        verify(redis).hasKey("huagong:session:7:sid-1");
    }

    @Test
    void missingSessionIsRejected() {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        when(redis.hasKey(anyString())).thenReturn(Mono.just(false));
        JwtGatewayFilter filter = filter(redis, true, false, false, 0);
        AtomicBoolean called = new AtomicBoolean();
        MockServerWebExchange exchange = exchange(token("sid-1"));

        filter.filter(exchange, chain(called)).block();

        assertThat(called).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("A0403");
    }

    @Test
    void legacyTokenWithoutSidDependsOnStrictSwitch() {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        AtomicBoolean permissive = new AtomicBoolean();
        filter(redis, true, false, false, 0)
                .filter(exchange(token(null)), chain(permissive)).block();
        assertThat(permissive).isTrue();

        AtomicBoolean strict = new AtomicBoolean();
        MockServerWebExchange exchange = exchange(token(null));
        filter(redis, true, true, false, 0).filter(exchange, chain(strict)).block();
        assertThat(strict).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void redisFailureFailsClosedOrOpenAsConfigured() {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        when(redis.hasKey(anyString()))
                .thenReturn(Mono.error(new RuntimeException("redis down")));

        AtomicBoolean closedCalled = new AtomicBoolean();
        MockServerWebExchange closed = exchange(token("sid-1"));
        filter(redis, true, false, false, 0).filter(closed, chain(closedCalled)).block();
        assertThat(closedCalled).isFalse();
        assertThat(closed.getResponse().getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(closed.getResponse().getBodyAsString().block()).contains("8888");

        AtomicBoolean openCalled = new AtomicBoolean();
        filter(redis, true, false, true, 0)
                .filter(exchange(token("sid-1")), chain(openCalled)).block();
        assertThat(openCalled).isTrue();
    }

    @Test
    void sessionLookupIsCachedForOneSecond() {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        when(redis.hasKey(anyString())).thenReturn(Mono.just(true));
        JwtGatewayFilter filter = filter(redis, true, false, false, 1000);

        filter.filter(exchange(token("sid-1")), chain(new AtomicBoolean())).block();
        filter.filter(exchange(token("sid-1")), chain(new AtomicBoolean())).block();

        verify(redis, times(1)).hasKey("huagong:session:7:sid-1");
    }

    private static JwtGatewayFilter filter(ReactiveStringRedisTemplate redis,
                                           boolean enabled, boolean strictSid,
                                           boolean failOpen, long cacheMs) {
        GatewayProperties properties = new GatewayProperties(
                UPSTREAM, SECRET, Map.of(),
                new GatewayProperties.AuthNative(false, null), Map.of());
        return new JwtGatewayFilter(properties, redis, enabled, strictSid, failOpen, cacheMs);
    }

    private static MockServerWebExchange exchange(String token) {
        return MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/crm/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .build());
    }

    private static WebFilterChain chain(AtomicBoolean called) {
        return exchange -> {
            called.set(true);
            return Mono.empty();
        };
    }

    private static String token(String sessionId) {
        var builder = Jwts.builder()
                .subject("42")
                .claim("tenantId", 7L)
                .claim("tenantCode", "default")
                .claim("isolationMode", "SHARED")
                .claim("type", "access")
                .claim("roles", List.of("R_SUPER"));
        if (sessionId != null) {
            builder.claim("sid", sessionId);
        }
        return builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}
