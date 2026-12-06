package com.huagong.erp.identity.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises the Redis session path (not the in-memory fallback): login writes
 * a session, refresh rotates refreshJti, a second registry instance sees the
 * same session, and kick removes it.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SessionRedisTest {

    private static final String PASSWORD = "Secret@123";

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("identity.redis-enabled", () -> "true");
    }

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwt;

    @Autowired
    private IdentityProperties identityProperties;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private SessionRegistryService sessions;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + port)
                .build();
        jdbc.update("DELETE FROM sys_login_log");
        jdbc.update("DELETE FROM sys_user_mfa");
        jdbc.update("DELETE FROM sys_user_role");
        jdbc.update("DELETE FROM sys_user");
        jdbc.update("DELETE FROM sys_role");
        jdbc.update("INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status) "
                + "VALUES (1, 1, 'R_SUPER', '超级管理员', 'ALL', 1, 1)");
        redis.getConnectionFactory().getConnection().serverCommands().flushAll();
    }

    @Test
    void redisSessionIsSharedRotatedAndKicked() throws Exception {
        createUser(2001, "redis_user");
        JsonNode login = login("redis_user");
        String accessToken = login.path("token").asText();
        String refreshToken = login.path("refreshToken").asText();
        String sessionId = jwt.sessionIdOf(jwt.parse(accessToken));
        String key = "huagong:session:1:" + sessionId;

        assertThat(Boolean.TRUE.equals(redis.hasKey(key))).isTrue();
        assertThat(redis.opsForHash().get(key, "userId")).isEqualTo("2001");
        assertThat(redis.opsForHash().get(key, "refreshJti"))
                .isEqualTo(jwt.parse(refreshToken).getId());

        SessionRegistryService replica =
                new SessionRegistryService(identityProperties, redis);
        assertThat(replica.find(1L, sessionId)).isPresent();
        assertThat(replica.list(1L)).extracting(
                        SessionRegistryService.SessionRecord::sessionId)
                .contains(sessionId);

        JsonNode refreshed = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", refreshToken));
        assertThat(refreshed.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        String newRefresh = refreshed.path("data").path("refreshToken").asText();
        assertThat(jwt.sessionIdOf(jwt.parse(
                refreshed.path("data").path("token").asText()))).isEqualTo(sessionId);
        assertThat(redis.opsForHash().get(key, "refreshJti"))
                .isEqualTo(jwt.parse(newRefresh).getId());
        assertThat(replica.find(1L, sessionId).orElseThrow().refreshJti())
                .isEqualTo(jwt.parse(newRefresh).getId());

        JsonNode reuse = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", refreshToken));
        assertThat(reuse.path("code").asText()).isEqualTo(AuthErrorCodes.LOGOUT);

        JsonNode kicked = internalPost("/internal/sessions/" + sessionId
                + "/kick?tenantId=1");
        assertThat(kicked.path("data").asBoolean()).isTrue();
        assertThat(Boolean.FALSE.equals(redis.hasKey(key))).isTrue();
        assertThat(replica.find(1L, sessionId)).isEmpty();
        JsonNode afterKick = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", newRefresh));
        assertThat(afterKick.path("code").asText()).isEqualTo(AuthErrorCodes.LOGOUT);
    }

    @Test
    void kickUserRemovesEverySession() throws Exception {
        createUser(2002, "kick_all");
        String firstAccess = login("kick_all").path("token").asText();
        String secondAccess = login("kick_all").path("token").asText();
        String firstSid = jwt.sessionIdOf(jwt.parse(firstAccess));
        String secondSid = jwt.sessionIdOf(jwt.parse(secondAccess));
        assertThat(Boolean.TRUE.equals(redis.hasKey("huagong:session:1:" + firstSid)))
                .isTrue();
        assertThat(Boolean.TRUE.equals(redis.hasKey("huagong:session:1:" + secondSid)))
                .isTrue();

        JsonNode kicked = internalPost("/internal/sessions/kick-user"
                + "?tenantId=1&userId=2002");
        assertThat(kicked.path("data").asInt()).isEqualTo(2);
        assertThat(sessions.list(1L).stream()
                .filter(session -> session.userId() == 2002L).toList()).isEmpty();
        assertThat(Boolean.FALSE.equals(redis.hasKey("huagong:session:1:" + firstSid)))
                .isTrue();
        assertThat(Boolean.FALSE.equals(redis.hasKey("huagong:session:1:" + secondSid)))
                .isTrue();
    }

    private void createUser(long id, String username) {
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, status)
                VALUES (?, 1, ?, ?, 1)
                """, id, username, passwordEncoder.encode(PASSWORD));
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, 1)", id);
    }

    private JsonNode login(String username) {
        JsonNode result = post("/api/v1/auth/login",
                Map.of("userName", username, "password", PASSWORD));
        assertThat(result.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        return result.path("data");
    }

    private JsonNode post(String path, Map<String, Object> body) {
        String response = client.post().uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult().getResponseBody();
        return read(response);
    }

    private JsonNode internalPost(String uri) {
        String response = client.post().uri(uri)
                .header("X-Internal-Token", "test-internal-token")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult().getResponseBody();
        return read(response);
    }

    private JsonNode read(String response) {
        return objectMapper.readTree(response);
    }
}
