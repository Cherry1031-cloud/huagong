package com.huagong.erp.identity.auth;

import com.huagong.erp.identity.auth.mfa.MfaCipher;
import com.huagong.erp.identity.auth.mfa.MfaService;
import com.huagong.erp.identity.auth.mfa.TotpService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end native login against an in-memory tenant schema. The configured
 * auth upstream points at a closed port, so a successful response also proves
 * the native controller handles the request instead of the facade.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthFlowTest {

    private static final String PASSWORD = "Secret@123";

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private IdentityProperties identityProperties;

    @Autowired
    private JwtTokenService jwt;

    @Autowired
    private TokenRevocationService revocation;

    @Autowired
    private MfaCipher mfaCipher;

    @Autowired
    private TotpService totpService;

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
        sessions.list(1L).forEach(session ->
                sessions.delete(1L, session.sessionId()));
        jdbc.update("DELETE FROM sys_tenant WHERE id <> 1");
        jdbc.update("INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status) "
                + "VALUES (1, 1, 'R_SUPER', '超级管理员', 'ALL', 1, 1)");
    }

    @Test
    void passwordLoginIssuesTokensAndWritesSuccessLog() throws Exception {
        createUser(1001, "alice");

        JsonNode data = login("alice", PASSWORD);

        String accessToken = data.path("token").asText();
        assertThat(accessToken).isNotBlank();
        assertThat(data.path("refreshToken").asText()).isNotBlank();
        assertThat(data.path("mfaRequired").isMissingNode() || data.path("mfaRequired").isNull()).isTrue();

        Claims claims = jwt.parse(accessToken);
        assertThat(claims.getSubject()).isEqualTo("1001");
        assertThat(jwt.tenantIdOf(claims)).isEqualTo(1L);
        assertThat(jwt.tenantCodeOf(claims)).isEqualTo("default");
        assertThat(jwt.isolationModeOf(claims)).isEqualTo("SHARED");
        assertThat(jwt.typeOf(claims)).isEqualTo(JwtTokenService.TYPE_ACCESS);
        assertThat(jwt.rolesOf(claims)).containsExactly("R_SUPER");

        String sessionId = jwt.sessionIdOf(claims);
        assertThat(sessionId).isNotBlank();
        assertThat(jwt.sessionIdOf(jwt.parse(data.path("refreshToken").asText())))
                .isEqualTo(sessionId);
        SessionRegistryService.SessionRecord session = sessions.find(1L, sessionId)
                .orElseThrow();
        assertThat(session.userId()).isEqualTo(1001L);
        assertThat(session.username()).isEqualTo("alice");
        assertThat(sessions.list(1L)).extracting(SessionRegistryService.SessionRecord::sessionId)
                .contains(sessionId);

        List<Map<String, Object>> logs = jdbc.queryForList(
                "SELECT success, message FROM sys_login_log WHERE username = 'alice'");
        assertThat(logs).hasSize(1);
        assertThat(((Number) logs.get(0).get("success")).intValue()).isEqualTo(1);
        assertThat(logs.get(0).get("message")).isEqualTo("登录成功");
    }

    @Test
    void wrongPasswordReturnsUniformErrorAndLogsFailure() throws Exception {
        createUser(1002, "mallory");

        JsonNode result = post("/api/v1/auth/login",
                Map.of("userName", "mallory", "password", "wrong-password"));

        assertThat(result.path("code").asText()).isEqualTo(AuthErrorCodes.UNAUTHORIZED);
        assertThat(result.path("msg").asText()).isEqualTo("用户名或密码错误");

        List<Map<String, Object>> logs = jdbc.queryForList(
                "SELECT success, message FROM sys_login_log WHERE username = 'mallory'");
        assertThat(logs).hasSize(1);
        assertThat(((Number) logs.get(0).get("success")).intValue()).isEqualTo(0);
        assertThat(logs.get(0).get("message")).isEqualTo("用户名或密码错误");
    }

    @Test
    void accountLocksAfterFiveConsecutiveFailures() throws Exception {
        createUser(1003, "locky");

        for (int i = 0; i < 5; i++) {
            JsonNode failure = post("/api/v1/auth/login",
                    Map.of("userName", "locky", "password", "wrong-password"));
            assertThat(failure.path("code").asText()).isEqualTo(AuthErrorCodes.UNAUTHORIZED);
        }

        JsonNode blocked = post("/api/v1/auth/login",
                Map.of("userName", "locky", "password", PASSWORD));

        assertThat(blocked.path("code").asText()).isEqualTo(AuthErrorCodes.FORBIDDEN);
        assertThat(blocked.path("msg").asText()).contains("登录失败次数过多");
    }

    @Test
    void mfaLoginRequiresTotpBeforeIssuingTokens() throws Exception {
        createUser(1004, "mfa_user");
        String secret = totpService.generateSecret();
        insertMfa(1004, secret, null);

        JsonNode challenge = login("mfa_user", PASSWORD);

        assertThat(challenge.path("mfaRequired").asBoolean()).isTrue();
        assertThat(challenge.path("token").isMissingNode() || challenge.path("token").isNull()).isTrue();
        String mfaToken = challenge.path("mfaToken").asText();
        assertThat(mfaToken).isNotBlank();

        JsonNode tokens = post("/api/v1/auth/mfa/verify",
                Map.of("mfaToken", mfaToken, "code", currentCode(secret)));

        assertThat(tokens.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        assertThat(tokens.path("data").path("token").asText()).isNotBlank();
        assertThat(tokens.path("data").path("refreshToken").asText()).isNotBlank();

        List<Map<String, Object>> logs = jdbc.queryForList(
                "SELECT success FROM sys_login_log WHERE username = 'mfa_user'");
        assertThat(logs).hasSize(1);
        assertThat(((Number) logs.get(0).get("success")).intValue()).isEqualTo(1);
    }

    @Test
    void mfaRejectsWrongCodeAndRevokesNothing() throws Exception {
        createUser(1005, "mfa_wrong");
        String secret = totpService.generateSecret();
        insertMfa(1005, secret, null);
        String mfaToken = login("mfa_wrong", PASSWORD).path("mfaToken").asText();

        JsonNode result = post("/api/v1/auth/mfa/verify",
                Map.of("mfaToken", mfaToken, "code", "000000"));

        assertThat(result.path("code").asText()).isEqualTo(AuthErrorCodes.UNAUTHORIZED);
        assertThat(result.path("msg").asText()).isEqualTo("动态验证码不正确");
    }

    @Test
    void recoveryCodeCanBeUsedOnce() throws Exception {
        createUser(1006, "mfa_recovery");
        String secret = totpService.generateSecret();
        String firstCode = "ABCD-EFGH";
        String secondCode = "IJKL-MNOP";
        String stored = MfaService.hashRecoveryCode(firstCode) + ","
                + MfaService.hashRecoveryCode(secondCode);
        insertMfa(1006, secret, stored);

        String firstChallenge = login("mfa_recovery", PASSWORD).path("mfaToken").asText();
        JsonNode first = post("/api/v1/auth/mfa/verify",
                Map.of("mfaToken", firstChallenge, "code", firstCode));
        assertThat(first.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);

        String remaining = jdbc.queryForObject(
                "SELECT recovery_codes FROM sys_user_mfa WHERE user_id = 1006", String.class);
        assertThat(remaining).isEqualTo(MfaService.hashRecoveryCode(secondCode));

        String secondChallenge = login("mfa_recovery", PASSWORD).path("mfaToken").asText();
        JsonNode reused = post("/api/v1/auth/mfa/verify",
                Map.of("mfaToken", secondChallenge, "code", firstCode));
        assertThat(reused.path("code").asText()).isEqualTo(AuthErrorCodes.UNAUTHORIZED);
    }

    @Test
    void refreshRotatesAndOldRefreshTokenIsRejected() throws Exception {
        createUser(1007, "rotator");

        JsonNode data = login("rotator", PASSWORD);
        String firstRefresh = data.path("refreshToken").asText();
        String sessionId = jwt.sessionIdOf(jwt.parse(data.path("token").asText()));

        JsonNode refreshed = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", firstRefresh));

        assertThat(refreshed.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        String secondRefresh = refreshed.path("data").path("refreshToken").asText();
        assertThat(secondRefresh).isNotBlank().isNotEqualTo(firstRefresh);
        assertThat(jwt.sessionIdOf(jwt.parse(
                refreshed.path("data").path("token").asText()))).isEqualTo(sessionId);
        SessionRegistryService.SessionRecord rotated = sessions.find(1L, sessionId)
                .orElseThrow();
        assertThat(rotated.refreshJti()).isEqualTo(jwt.parse(secondRefresh).getId());

        JsonNode reuse = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", firstRefresh));
        assertThat(reuse.path("code").asText()).isEqualTo(AuthErrorCodes.LOGOUT);
    }

    @Test
    void logoutRevokesAccessAndRefreshTokens() throws Exception {
        createUser(1008, "quitter");

        JsonNode data = login("quitter", PASSWORD);
        String accessToken = data.path("token").asText();
        String refreshToken = data.path("refreshToken").asText();

        String logoutBody = client.post().uri("/api/v1/auth/logout")
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("refreshToken", refreshToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();
        JsonNode logout = read(logoutBody);

        assertThat(logout.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        assertThat(revocation.isRevoked(jwt.parse(accessToken).getId())).isTrue();
        assertThat(revocation.isRevoked(jwt.parse(refreshToken).getId())).isTrue();
        String sessionId = jwt.sessionIdOf(jwt.parse(accessToken));
        assertThat(sessions.find(1L, sessionId)).isEmpty();

        JsonNode refreshAfterLogout = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", refreshToken));
        assertThat(refreshAfterLogout.path("code").asText()).isEqualTo(AuthErrorCodes.LOGOUT);
    }

    @Test
    void listsAndKicksOnlineSessions() throws Exception {
        createUser(1010, "online");
        JsonNode login1 = login("online", PASSWORD);
        JsonNode login2 = login("online", PASSWORD);
        String sessionId = jwt.sessionIdOf(jwt.parse(login1.path("token").asText()));
        String firstRefresh = login1.path("refreshToken").asText();

        JsonNode listed = internalGet("/internal/sessions?tenantId=1");
        assertThat(listed.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        java.util.List<String> sessionIds = new java.util.ArrayList<>();
        listed.path("data").forEach(node -> sessionIds.add(node.path("sessionId").asText()));
        assertThat(sessionIds).contains(sessionId,
                jwt.sessionIdOf(jwt.parse(login2.path("token").asText())));

        JsonNode kicked = internalPost("/internal/sessions/" + sessionId
                + "/kick?tenantId=1");
        assertThat(kicked.path("data").asBoolean()).isTrue();
        assertThat(sessions.find(1L, sessionId)).isEmpty();

        JsonNode refreshAfterKick = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", firstRefresh));
        assertThat(refreshAfterKick.path("code").asText()).isEqualTo(AuthErrorCodes.LOGOUT);

        JsonNode kickedUser = internalPost("/internal/sessions/kick-user"
                + "?tenantId=1&userId=1010");
        assertThat(kickedUser.path("data").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(sessions.list(1L).stream()
                .filter(session -> session.userId() == 1010L).toList()).isEmpty();

        client.post().uri("/internal/sessions/kick-user?tenantId=1&userId=1010")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    private JsonNode internalGet(String uri) {
        String body = client.get().uri(uri)
                .header("X-Internal-Token", "test-internal-token")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult().getResponseBody();
        return read(body);
    }

    private JsonNode internalPost(String uri) {
        String body = client.post().uri(uri)
                .header("X-Internal-Token", "test-internal-token")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult().getResponseBody();
        return read(body);
    }

    @Test
    void rejectsExpiredTenant() throws Exception {
        createUser(1009, "expired_user");
        jdbc.update("""
                INSERT INTO sys_tenant (id, code, name, status, isolation_mode, expire_at)
                VALUES (2, 'expired', '已到期租户', 1, 'SHARED', ?)
                """, LocalDate.now().minusDays(1));

        JsonNode result = post("/api/v1/auth/login",
                Map.of("userName", "expired_user", "password", PASSWORD, "tenantCode", "expired"));

        assertThat(result.path("code").asText()).isEqualTo(AuthErrorCodes.FORBIDDEN);
        assertThat(result.path("msg").asText()).isEqualTo("租户不存在、已停用或已到期");
    }

    @Test
    void acceptsRefreshTokenIssuedBeforeCutoverWithoutTenantCode() throws Exception {
        createUser(1010, "legacy_user");
        // Shape minted by the monolith before the switch: tenantId, but no tenantCode.
        String legacyToken = Jwts.builder()
                .issuer("huagong-erp")
                .subject("1010")
                .claim("tenantId", 1L)
                .claim("type", JwtTokenService.TYPE_REFRESH)
                .id(UUID.randomUUID().toString())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(identityProperties.jwt().secret().getBytes(StandardCharsets.UTF_8)))
                .compact();

        JsonNode result = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", legacyToken));

        assertThat(result.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        assertThat(result.path("data").path("token").asText()).isNotBlank();
    }

    @Test
    void validationErrorsUseBusinessEnvelope() throws Exception {
        JsonNode result = post("/api/v1/auth/login", Map.of("userName", "alice"));

        assertThat(result.path("code").asText()).isEqualTo(AuthErrorCodes.BAD_REQUEST);
    }

    private void createUser(long id, String username) {
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, status)
                VALUES (?, 1, ?, ?, 1)
                """, id, username, passwordEncoder.encode(PASSWORD));
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, 1)", id);
    }

    private void insertMfa(long userId, String plainSecret, String recoveryCodes) {
        jdbc.update("""
                INSERT INTO sys_user_mfa (id, tenant_id, user_id, secret, enabled, recovery_codes)
                VALUES (?, 1, ?, ?, 1, ?)
                """, userId + 100, userId, mfaCipher.encrypt(plainSecret), recoveryCodes);
    }

    private JsonNode login(String username, String password) {
        JsonNode result = post("/api/v1/auth/login",
                Map.of("userName", username, "password", password));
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
                .returnResult()
                .getResponseBody();
        return read(response);
    }

    private JsonNode read(String response) {
        try {
            return objectMapper.readTree(response);
        } catch (Exception ex) {
            throw new IllegalStateException("cannot parse response: " + response, ex);
        }
    }

    private String currentCode(String secret) {
        long step = Instant.now().getEpochSecond() / 30;
        return "%06d".formatted(totpService.generate(secret, step));
    }
}
