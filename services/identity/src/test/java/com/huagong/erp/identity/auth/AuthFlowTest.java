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

    @Autowired
    private SessionAuditCleanupJob auditCleanupJob;

    @Autowired
    private SessionExpiryScanner sessionExpiryScanner;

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
        jdbc.update("DELETE FROM sys_role_template");
        jdbc.update("DELETE FROM sys_permission_template_item");
        jdbc.update("DELETE FROM sys_permission_template");
        jdbc.update("DELETE FROM sys_role_menu");
        jdbc.update("DELETE FROM sys_role_dept");
        jdbc.update("DELETE FROM sys_role_company");
        jdbc.update("DELETE FROM sys_company");
        jdbc.update("DELETE FROM sys_menu");
        jdbc.update("DELETE FROM sys_role");
        sessions.list(1L).forEach(session ->
                sessions.delete(1L, session.sessionId()));
        sessions.list(2L).forEach(session ->
                sessions.delete(2L, session.sessionId()));
        try {
            jdbc.update("DELETE FROM sys_session_audit");
        } catch (RuntimeException ignored) {
            // Table is created lazily on the first kick.
        }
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
        List<String> actions = jdbc.queryForList(
                "SELECT action FROM sys_session_audit WHERE user_id = ?",
                String.class, 1004L);
        assertThat(actions).contains(SessionAuditService.MFA_SUCCESS,
                SessionAuditService.LOGIN_SUCCESS);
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
        List<String> actions = jdbc.queryForList(
                "SELECT action FROM sys_session_audit WHERE user_id = ?",
                String.class, 1005L);
        assertThat(actions).contains(SessionAuditService.MFA_FAILURE);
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
    void writesSessionAuditForLoginRefreshLogoutAndCleanup() throws Exception {
        createUser(1011, "audit_user");
        JsonNode data = login("audit_user", PASSWORD);
        String accessToken = data.path("token").asText();
        String refreshToken = data.path("refreshToken").asText();
        String sessionId = jwt.sessionIdOf(jwt.parse(accessToken));

        JsonNode refreshed = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", refreshToken));
        assertThat(refreshed.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);

        client.post().uri("/api/v1/auth/logout")
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("refreshToken", refreshToken))
                .exchange()
                .expectStatus().isOk();

        JsonNode failedLogin = post("/api/v1/auth/login",
                Map.of("userName", "audit_user", "password", "wrong-password"));
        assertThat(failedLogin.path("code").asText())
                .isEqualTo(AuthErrorCodes.UNAUTHORIZED);

        List<String> actions = jdbc.queryForList(
                "SELECT action FROM sys_session_audit WHERE user_id = ? ORDER BY created_at",
                String.class, 1011L);
        assertThat(actions).contains(SessionAuditService.LOGIN_SUCCESS,
                SessionAuditService.REFRESH, SessionAuditService.LOGOUT,
                SessionAuditService.LOGIN_FAILURE);
        String storedSession = jdbc.queryForObject(
                "SELECT session_id FROM sys_session_audit WHERE user_id = ?"
                        + " AND action = 'LOGIN_SUCCESS'"
                        + " ORDER BY created_at DESC LIMIT 1",
                String.class, 1011L);
        assertThat(storedSession).isNotBlank();

        JsonNode expiredLogin = login("audit_user", PASSWORD);
        String expiredSid = jwt.sessionIdOf(jwt.parse(expiredLogin.path("token").asText()));
        sessions.delete(1L, expiredSid);
        JsonNode afterExpiry = post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", expiredLogin.path("refreshToken").asText()));
        assertThat(afterExpiry.path("code").asText()).isEqualTo(AuthErrorCodes.LOGOUT);
        List<String> expiryActions = jdbc.queryForList(
                "SELECT action FROM sys_session_audit WHERE user_id = ?"
                        + " AND action = 'SESSION_EXPIRED'",
                String.class, 1011L);
        assertThat(expiryActions).hasSize(1);

        jdbc.update("""
                INSERT INTO sys_session_audit
                    (id, tenant_id, session_id, user_id, action, actor_id, reason,
                     ip, ua, created_at)
                VALUES (?, 1, 'old-session', 1011, 'LOGIN_SUCCESS', 1011, 'old',
                        NULL, NULL, ?)
                """, 999999L, java.time.LocalDateTime.now().minusDays(200));
        auditCleanupJob.cleanup();
        Integer oldRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_session_audit WHERE id = 999999",
                Integer.class);
        assertThat(oldRows).isZero();
    }

    @Test
    void permissionTemplateAppliesMenusAndDataScope() throws Exception {
        createUser(1L, 4001L, "perm_admin", 1L);
        jdbc.update("""
                INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status)
                VALUES (30, 1, 'R_TEST', '测试角色', 'SELF', 3, 1)
                """);
        jdbc.update("""
                INSERT INTO sys_menu (id, tenant_id, parent_id, route_name, title, type,
                                      path, component, permission, status)
                VALUES
                (1000, 1, 0, 'system', '系统管理', 'M', '/system', 'layout.base', NULL, 1),
                (1130, 1, 1000, 'system_sessions', '在线用户', 'C', '/system/sessions',
                 'view.manage_session', 'system:session:query', 1),
                (1260, 1, 1130, 'system_session_kick', '踢下线', 'F', '', '',
                 'system:session:kick', 1)
                """);
        jdbc.update("""
                INSERT INTO sys_company (id, tenant_id, code, name, sort, status, is_default)
                VALUES (101, 1, 'company_a', '甲公司', 1, 1, 1),
                       (102, 1, 'company_b', '乙公司', 2, 1, 0)
                """);
        JsonNode login = login("perm_admin", PASSWORD);
        String token = login.path("token").asText();

        JsonNode created = postWithToken("/api/v1/system/permission-templates", token,
                Map.of("code", "TPL-SESSION", "name", "会话管理模板",
                        "scopeType", "ROLE",
                        "items", List.of(
                                Map.of("itemType", "MENU",
                                        "itemValue", "system:session:query"),
                                Map.of("itemType", "BUTTON",
                                        "itemValue", "system:session:kick"),
                                Map.of("itemType", "DATA_SCOPE",
                                        "itemValue", "CUSTOM"),
                                Map.of("itemType", "DEPT", "itemValue", "100"),
                                Map.of("itemType", "COMPANY", "itemValue", "101"))));
        assertThat(created.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        String templateId = created.path("data").asText();

        JsonNode applied = postWithToken(
                "/api/v1/system/permission-templates/" + templateId + "/apply", token,
                Map.of("roleId", 30));
        assertThat(applied.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        assertThat(applied.path("data").path("dataScope").asText()).isEqualTo("CUSTOM");
        assertThat(applied.path("data").path("menuCount").asInt()).isEqualTo(3);
        assertThat(applied.path("data").path("deptCount").asInt()).isEqualTo(1);
        assertThat(applied.path("data").path("companyCount").asInt()).isEqualTo(1);

        Integer menus = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu WHERE tenant_id = 1 AND role_id = 30",
                Integer.class);
        String scope = jdbc.queryForObject(
                "SELECT data_scope FROM sys_role WHERE tenant_id = 1 AND id = 30",
                String.class);
        Integer depts = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_dept WHERE tenant_id = 1 AND role_id = 30",
                Integer.class);
        Integer bindings = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_template WHERE tenant_id = 1 AND role_id = 30",
                Integer.class);
        Integer companies = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_company WHERE tenant_id = 1 AND role_id = 30",
                Integer.class);
        assertThat(menus).isEqualTo(3);
        assertThat(scope).isEqualTo("CUSTOM");
        assertThat(depts).isEqualTo(1);
        assertThat(companies).isEqualTo(1);
        assertThat(bindings).isEqualTo(1);

        JsonNode listed = getWithToken("/api/v1/system/permission-templates", token);
        assertThat(listed.path("data").size()).isEqualTo(1);
        assertThat(listed.path("data").get(0).path("items").size()).isEqualTo(5);

        createUser(1L, 4002L, "template_user", 30L);
        JsonNode templateLogin = login("template_user", PASSWORD);
        JsonNode sessionsByPermission = getWithToken(
                "/api/v1/system/sessions", templateLogin.path("token").asText());
        assertThat(sessionsByPermission.path("code").asText())
                .isEqualTo(AuthErrorCodes.SUCCESS);

        JsonNode audit = getWithToken("/api/v1/system/permission-changes", token);
        assertThat(audit.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        List<String> actions = new java.util.ArrayList<>();
        audit.path("data").path("records")
                .forEach(node -> actions.add(node.path("action").asText()));
        assertThat(actions).contains(PermissionChangeService.TEMPLATE_CREATED,
                PermissionChangeService.TEMPLATE_APPLIED);
        assertThat(audit.path("data").path("records").get(0).path("actorId").asText())
                .isEqualTo("4001");
    }

    @Test
    void mobileTemplateItemsOnlyGrantMobileMenus() throws Exception {
        createUser(1L, 4101L, "mobile_admin", 1L);
        jdbc.update("""
                INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status)
                VALUES (31, 1, 'R_MOBILE', '移动角色', 'SELF', 4, 1)
                """);
        jdbc.update("""
                INSERT INTO sys_menu (id, tenant_id, parent_id, route_name, title, type,
                                      path, component, permission, status)
                VALUES
                (2000, 1, 0, 'system', '系统管理', 'M', '/system', 'layout.base', NULL, 1),
                (2130, 1, 2000, 'system_approvals', '待办审批', 'C', '/system/approvals',
                 'view.approval', 'approval:query', 1),
                (9000, 1, 0, 'mobile', '移动端', 'M', '/m', 'layout.blank', NULL, 1),
                (9200, 1, 9000, 'mobile_approvals', '待办审批', 'C', '/m/approvals',
                 'view.mobile_approvals', 'approval:query', 1)
                """);
        String token = login("mobile_admin", PASSWORD).path("token").asText();

        String templateId = postWithToken("/api/v1/system/permission-templates", token,
                Map.of("code", "TPL-MOBILE", "name", "移动端模板",
                        "scopeType", "ROLE",
                        "items", List.of(Map.of("itemType", "MOBILE",
                                "itemValue", "approval:query"))))
                .path("data").asText();

        JsonNode applied = postWithToken(
                "/api/v1/system/permission-templates/" + templateId + "/apply", token,
                Map.of("roleId", 31));
        assertThat(applied.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        assertThat(applied.path("data").path("menuCount").asInt()).isEqualTo(2);
        assertThat(applied.path("data").path("companyCount").asInt()).isZero();

        List<Long> menuIds = jdbc.queryForList(
                "SELECT menu_id FROM sys_role_menu WHERE tenant_id = 1 AND role_id = 31",
                Long.class);
        assertThat(menuIds).containsExactlyInAnyOrder(9000L, 9200L);
    }

    @Test
    void identityRoleCrudAndUserAssignmentAreAudited() throws Exception {
        createUser(1L, 5001L, "role_admin", 1L);
        createUser(1L, 5002L, "role_target", 1L);
        jdbc.update("""
                INSERT INTO sys_menu (id, tenant_id, parent_id, route_name, title, type,
                                      path, component, permission, status)
                VALUES (1000, 1, 0, 'system', '系统管理', 'M', '/system', 'layout.base', NULL, 1),
                       (1130, 1, 1000, 'system_sessions', '在线用户', 'C', '/system/sessions',
                        'view.manage_session', 'system:session:query', 1)
                """);
        String token = login("role_admin", PASSWORD).path("token").asText();

        JsonNode created = postWithToken("/api/v1/system/roles", token,
                Map.of("code", "R_IDENTITY", "name", "Identity角色",
                        "dataScope", "SELF", "sort", 5, "status", 1));
        assertThat(created.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        String roleId = created.path("data").asText();

        JsonNode assignedMenus = putWithToken(
                "/api/v1/system/roles/" + roleId + "/menus", token,
                Map.of("ids", List.of(1130)));
        assertThat(assignedMenus.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        JsonNode scope = putWithToken(
                "/api/v1/system/roles/" + roleId + "/data-scope", token,
                Map.of("dataScope", "CUSTOM", "deptIds", List.of(100)));
        assertThat(scope.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);

        jdbc.update("""
                INSERT INTO sys_company (id, tenant_id, code, name, sort, status, is_default)
                VALUES (201, 1, 'company_c', '丙公司', 1, 1, 1),
                       (202, 1, 'company_d', '丁公司', 2, 1, 0)
                """);
        JsonNode companies = putWithToken(
                "/api/v1/system/roles/" + roleId + "/companies", token,
                Map.of("ids", List.of(201)));
        assertThat(companies.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);

        JsonNode view = getWithToken("/api/v1/system/roles/" + roleId, token);
        assertThat(texts(view.path("data").path("menuIds"))).contains("1130");
        assertThat(view.path("data").path("dataScope").asText()).isEqualTo("CUSTOM");
        assertThat(texts(view.path("data").path("deptIds"))).contains("100");
        assertThat(texts(view.path("data").path("companyIds"))).containsExactly("201");

        JsonNode userAssigned = putWithToken(
                "/api/v1/system/roles/users/5002", token,
                Map.of("roleIds", List.of(Long.parseLong(roleId))));
        assertThat(userAssigned.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        JsonNode userRoles = getWithToken("/api/v1/system/roles/users/5002", token);
        assertThat(texts(userRoles.path("data"))).contains(roleId);

        JsonNode conflictDelete = deleteWithToken(
                "/api/v1/system/roles/" + roleId, token);
        assertThat(conflictDelete.path("code").asText()).isEqualTo(AuthErrorCodes.CONFLICT);

        putWithToken("/api/v1/system/roles/users/5002", token,
                Map.of("roleIds", List.of()));
        JsonNode deleted = deleteWithToken("/api/v1/system/roles/" + roleId, token);
        assertThat(deleted.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);

        JsonNode audit = getWithToken("/api/v1/system/permission-changes", token);
        List<String> actions = new java.util.ArrayList<>();
        audit.path("data").path("records")
                .forEach(node -> actions.add(node.path("action").asText()));
        assertThat(actions).contains(PermissionChangeService.ROLE_CREATED,
                PermissionChangeService.ROLE_MENUS_ASSIGNED,
                PermissionChangeService.ROLE_DATA_SCOPE_ASSIGNED,
                PermissionChangeService.ROLE_COMPANIES_ASSIGNED,
                PermissionChangeService.USER_ROLES_ASSIGNED,
                PermissionChangeService.ROLE_DELETED);
    }

    private List<String> texts(JsonNode node) {
        List<String> values = new java.util.ArrayList<>();
        node.forEach(item -> values.add(item.asText()));
        return values;
    }

    private JsonNode putWithToken(String uri, String token, Object body) {
        String response = client.put().uri(uri)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult().getResponseBody();
        return read(response);
    }

    private JsonNode deleteWithToken(String uri, String token) {
        String response = client.delete().uri(uri)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult().getResponseBody();
        return read(response);
    }

    @Test
    void expiryScanWorksWithInMemorySessions() {
        SessionRegistryService.SessionRecord record = sessions.create(1L, 9999L,
                "memory_expiry", "127.0.0.1", "test", "jti",
                java.time.Duration.ofSeconds(-1));

        int expired = sessionExpiryScanner.scanOnce();

        assertThat(expired).isGreaterThanOrEqualTo(1);
        assertThat(sessions.find(1L, record.sessionId())).isEmpty();
        Integer audits = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_session_audit WHERE session_id = ?"
                        + " AND action = 'SESSION_EXPIRED'",
                Integer.class, record.sessionId());
        assertThat(audits).isEqualTo(1);
    }

    @Test
    void systemSessionApiEnforcesPlatformAndTenantScope() throws Exception {
        jdbc.update("""
                INSERT INTO sys_tenant (id, code, name, status, isolation_mode)
                VALUES (2, 'tenant2', '租户二', 1, 'SHARED')
                """);
        jdbc.update("""
                INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status) VALUES
                (20, 2, 'R_SUPER', '租户管理员', 'ALL', 1, 1),
                (21, 2, 'R_SALES', '销售', 'SELF', 2, 1)
                """);
        createUser(1L, 3001L, "platform_admin", 1L);
        createUser(2L, 3002L, "tenant_admin", 20L);
        createUser(2L, 3003L, "plain_user", 21L);

        JsonNode platform = login("platform_admin", PASSWORD);
        JsonNode tenantAdmin = login("tenant_admin", PASSWORD, "tenant2");
        JsonNode plain = login("plain_user", PASSWORD, "tenant2");

        String platformToken = platform.path("token").asText();
        String tenantToken = tenantAdmin.path("token").asText();
        String plainToken = plain.path("token").asText();
        String platformSid = jwt.sessionIdOf(jwt.parse(platformToken));
        String tenantSid = jwt.sessionIdOf(jwt.parse(tenantToken));
        String plainSid = jwt.sessionIdOf(jwt.parse(plainToken));

        JsonNode all = getWithToken("/api/v1/system/sessions?tenantId=2", platformToken);
        assertThat(all.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        assertThat(sessionIds(all.path("data").path("records")))
                .contains(tenantSid, plainSid);
        assertThat(all.path("data").path("records").get(0)
                .has("refreshJti")).isFalse();

        JsonNode forcedOwn = getWithToken("/api/v1/system/sessions?tenantId=1", tenantToken);
        assertThat(forcedOwn.path("code").asText()).isEqualTo(AuthErrorCodes.SUCCESS);
        assertThat(sessionIds(forcedOwn.path("data").path("records")))
                .contains(tenantSid)
                .doesNotContain(platformSid);

        assertThat(getWithToken("/api/v1/system/sessions", plainToken)
                .path("code").asText()).isEqualTo(AuthErrorCodes.FORBIDDEN);
        assertThat(client.get().uri("/api/v1/system/sessions")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody())
                .contains(AuthErrorCodes.UNAUTHORIZED);

        JsonNode crossTenantKick = postWithToken(
                "/api/v1/system/sessions/" + platformSid + "/kick?tenantId=1",
                tenantToken);
        assertThat(crossTenantKick.path("code").asText())
                .isEqualTo(AuthErrorCodes.FORBIDDEN);

        JsonNode platformKick = postWithToken(
                "/api/v1/system/sessions/" + tenantSid + "/kick?tenantId=2",
                platformToken);
        assertThat(platformKick.path("data").asBoolean()).isTrue();
        assertThat(sessions.find(2L, tenantSid)).isEmpty();
        assertThat(post("/api/v1/auth/refreshToken",
                Map.of("refreshToken", tenantAdmin.path("refreshToken").asText()))
                .path("code").asText()).isEqualTo(AuthErrorCodes.LOGOUT);

        JsonNode userKick = postWithToken(
                "/api/v1/system/sessions/kick-user?tenantId=2&userId=3003",
                platformToken);
        assertThat(userKick.path("data").asInt()).isEqualTo(1);
        assertThat(sessions.find(2L, plainSid)).isEmpty();

        var kickAudit = jdbc.queryForMap(
                "SELECT * FROM sys_session_audit WHERE session_id = ? AND action = 'KICK'",
                tenantSid);
        assertThat(((Number) kickAudit.get("tenant_id")).longValue()).isEqualTo(2L);
        assertThat(((Number) kickAudit.get("actor_id")).longValue()).isEqualTo(3001L);
        assertThat(String.valueOf(kickAudit.get("reason"))).isEqualTo("platform admin kick");
        Integer userAudits = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_session_audit WHERE action = 'KICK_USER'",
                Integer.class);
        assertThat(userAudits).isEqualTo(1);
    }

    private JsonNode getWithToken(String uri, String token) {
        String response = client.get().uri(uri)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult().getResponseBody();
        return read(response);
    }

    private JsonNode postWithToken(String uri, String token) {
        return postWithToken(uri, token, null);
    }

    private JsonNode postWithToken(String uri, String token, Object body) {
        var responseSpec = body == null
                ? client.post().uri(uri)
                        .header("Authorization", "Bearer " + token).exchange()
                : client.post().uri(uri)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(body).exchange();
        String response = responseSpec
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult().getResponseBody();
        return read(response);
    }

    private java.util.List<String> sessionIds(JsonNode records) {
        java.util.List<String> ids = new java.util.ArrayList<>();
        records.forEach(node -> ids.add(node.path("sessionId").asText()));
        return ids;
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

    @Test
    void userDirectoryReturnsNamesAndRejectsBadToken() {
        createUser(1L, 7201L, "dave", 1L);
        jdbc.update("UPDATE sys_user SET real_name = 'Dave Zhang' WHERE id = 7201");

        client.get()
                .uri("/internal/identity/users?ids=7201,7202")
                .header("X-Internal-Token", "test-internal-token")
                .header("X-Tenant-Id", "1")
                .header("X-Tenant-Isolation", "SHARED")
                .exchange()
                .expectStatus().isOk()
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("users")).hasSize(1);
                    assertThat(body.path("users").get(0).path("id").asText())
                            .isEqualTo("7201");
                    assertThat(body.path("users").get(0).path("name").asText())
                            .isEqualTo("Dave Zhang");
                });

        client.get()
                .uri("/internal/identity/users?ids=7201")
                .header("X-Internal-Token", "wrong")
                .header("X-Tenant-Id", "1")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void roleDirectoryReturnsOnlyEnabledMembers() {
        jdbc.update("""
                INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status)
                VALUES (9101, 1, 'R_TEST', '测试角色', 'SELF', 0, 1)
                """);
        createUser(1L, 7101L, "alice", 9101L);
        createUser(1L, 7102L, "bob", 9101L);
        createUser(1L, 7103L, "carol", 9101L);
        jdbc.update("UPDATE sys_user SET status = 0 WHERE id = 7103");

        client.get()
                .uri("/internal/identity/roles/R_TEST/members")
                .header("X-Internal-Token", "test-internal-token")
                .header("X-Tenant-Id", "1")
                .header("X-Tenant-Isolation", "SHARED")
                .exchange()
                .expectStatus().isOk()
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("R_TEST");
                    assertThat(body.path("members")).hasSize(2);
                    assertThat(body.path("members").get(0).path("id").asText())
                            .isEqualTo("7101");
                    assertThat(body.path("members").get(0).path("name").asText())
                            .isEqualTo("alice");
                });

        client.get()
                .uri("/internal/identity/roles/R_TEST/members")
                .header("X-Internal-Token", "wrong")
                .header("X-Tenant-Id", "1")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    private void createUser(long id, String username) {
        createUser(1L, id, username, 1L);
    }

    private void createUser(long tenantId, long id, String username, long roleId) {
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, status)
                VALUES (?, ?, ?, ?, 1)
                """, id, tenantId, username, passwordEncoder.encode(PASSWORD));
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (?, ?, ?)",
                tenantId, id, roleId);
    }

    private void insertMfa(long userId, String plainSecret, String recoveryCodes) {
        jdbc.update("""
                INSERT INTO sys_user_mfa (id, tenant_id, user_id, secret, enabled, recovery_codes)
                VALUES (?, 1, ?, ?, 1, ?)
                """, userId + 100, userId, mfaCipher.encrypt(plainSecret), recoveryCodes);
    }

    private JsonNode login(String username, String password) {
        return login(username, password, null);
    }

    private JsonNode login(String username, String password, String tenantCode) {
        Map<String, Object> body = tenantCode == null
                ? Map.of("userName", username, "password", password)
                : Map.of("userName", username, "password", password,
                        "tenantCode", tenantCode);
        JsonNode result = post("/api/v1/auth/login", body);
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
