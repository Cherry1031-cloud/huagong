package com.huagong.erp.gateway;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.WebFilterChain;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Gateway session enforcement against a real Redis container: presence,
 * miss, legacy tokens, a second replica with its own cache, and Redis outage.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class GatewaySessionRedisTest {

    private static final String SECRET = "test-secret-at-least-32-bytes-long";

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("gateway.session-check.enabled", () -> "true");
        registry.add("gateway.session-check.strict-sid", () -> "false");
        registry.add("gateway.session-check.fail-open", () -> "false");
        registry.add("gateway.session-check.cache-ms", () -> "200");
        registry.add("gateway.upstream", () -> "http://127.0.0.1:1");
        registry.add("gateway.jwt-secret", () -> SECRET);
    }

    @Autowired
    private JwtGatewayFilter filter;

    @Autowired
    private ReactiveStringRedisTemplate redis;

    @BeforeEach
    void cleanRedis() {
        redis.getConnectionFactory().getReactiveConnection()
                .serverCommands().flushAll().block();
    }

    @Test
    @Order(1)
    void existingSessionAllowedAndKickTakesEffectAfterCache() {
        session("sid-1");
        AtomicBoolean first = new AtomicBoolean();
        filter.filter(exchange(token("sid-1")), chain(first)).block();
        assertThat(first).isTrue();

        redis.delete("huagong:session:7:sid-1").block();
        AtomicBoolean cached = new AtomicBoolean();
        filter.filter(exchange(token("sid-1")), chain(cached)).block();
        assertThat(cached).isTrue();

        sleep(300);
        AtomicBoolean afterCache = new AtomicBoolean();
        MockServerWebExchange denied = exchange(token("sid-1"));
        filter.filter(denied, chain(afterCache)).block();
        assertThat(afterCache).isFalse();
        assertThat(denied.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @Order(2)
    void missingSessionIsRejected() {
        AtomicBoolean called = new AtomicBoolean();
        MockServerWebExchange exchange = exchange(token("sid-2"));
        filter.filter(exchange, chain(called)).block();
        assertThat(called).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("A0403");
    }

    @Test
    @Order(3)
    void legacyTokenAllowedUnlessStrict() {
        AtomicBoolean permissive = new AtomicBoolean();
        filter.filter(exchange(token(null)), chain(permissive)).block();
        assertThat(permissive).isTrue();

        JwtGatewayFilter strict = new JwtGatewayFilter(properties(), redis,
                true, true, false, 0);
        AtomicBoolean denied = new AtomicBoolean();
        MockServerWebExchange exchange = exchange(token(null));
        strict.filter(exchange, chain(denied)).block();
        assertThat(denied).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @Order(4)
    void twoReplicasShareSessionState() {
        session("sid-4");
        LettuceConnectionFactory factory = new LettuceConnectionFactory(
                REDIS.getHost(), REDIS.getMappedPort(6379));
        factory.afterPropertiesSet();
        try {
            ReactiveStringRedisTemplate otherRedis = new ReactiveStringRedisTemplate(factory);
            JwtGatewayFilter replica = new JwtGatewayFilter(properties(), otherRedis,
                    true, false, false, 200);

            AtomicBoolean first = new AtomicBoolean();
            filter.filter(exchange(token("sid-4")), chain(first)).block();
            AtomicBoolean second = new AtomicBoolean();
            replica.filter(exchange(token("sid-4")), chain(second)).block();
            assertThat(first).isTrue();
            assertThat(second).isTrue();

            redis.delete("huagong:session:7:sid-4").block();
            sleep(300);
            AtomicBoolean firstAfter = new AtomicBoolean();
            filter.filter(exchange(token("sid-4")), chain(firstAfter)).block();
            AtomicBoolean secondAfter = new AtomicBoolean();
            replica.filter(exchange(token("sid-4")), chain(secondAfter)).block();
            assertThat(firstAfter).isFalse();
            assertThat(secondAfter).isFalse();
        } finally {
            factory.destroy();
        }
    }

    @Test
    @Order(5)
    void redisOutageFailsClosedOrOpenAsConfigured() {
        LettuceClientConfiguration client = LettuceClientConfiguration.builder()
                .commandTimeout(Duration.ofMillis(500))
                .build();
        LettuceConnectionFactory factory = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", 1), client);
        factory.afterPropertiesSet();
        try {
            ReactiveStringRedisTemplate downRedis = new ReactiveStringRedisTemplate(factory);
            JwtGatewayFilter closed = new JwtGatewayFilter(properties(), downRedis,
                    true, false, false, 0);
            MockServerWebExchange exchange = exchange(token("sid-5"));
            AtomicBoolean closedCalled = new AtomicBoolean();
            closed.filter(exchange, chain(closedCalled)).block();
            assertThat(closedCalled).isFalse();
            assertThat(exchange.getResponse().getStatusCode())
                    .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(exchange.getResponse().getBodyAsString().block()).contains("8888");

            JwtGatewayFilter open = new JwtGatewayFilter(properties(), downRedis,
                    true, false, true, 0);
            AtomicBoolean openCalled = new AtomicBoolean();
            open.filter(exchange(token("sid-5")), chain(openCalled)).block();
            assertThat(openCalled).isTrue();
        } finally {
            factory.destroy();
        }
    }

    private void session(String sid) {
        String key = "huagong:session:7:" + sid;
        redis.opsForHash().putAll(key, Map.of("userId", "42", "refreshJti", "jti")).block();
        redis.expire(key, Duration.ofMinutes(5)).block();
    }

    private static GatewayProperties properties() {
        return new GatewayProperties("http://127.0.0.1:1", SECRET, Map.of(),
                new GatewayProperties.AuthNative(false, null), Map.of());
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

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }
}
