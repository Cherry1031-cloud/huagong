package com.huagong.erp.platform.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Covers:
 *  - Public /public/tenant/lookup resolves active tenants by username without auth or password exposure.
 *  - Users in a non-default tenant can log in with just username+password (no tenantCode) on the new backend,
 *    and explicit tenantCode login also works and updates the right user's last_login_at.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantLookupAndAutoLoginTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private org.springframework.data.redis.core.StringRedisTemplate redis;

    @Autowired
    private com.huagong.erp.platform.auth.security.LoginAttemptService loginAttemptService;

    @Test
    void nonDefaultTenantUserCanLoginWithoutTenantCodeAndLookupReturnsTheirTenant() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tenantCode = "corp" + suffix;
        String companyName = "宇硕测试企业" + suffix;
        String username = "corpuser" + suffix;
        String password = "CorpPass@" + suffix;

        long tenantId = (System.nanoTime() & 0xffffffffffL) + 5000000000000L;
        jdbc.update("""
                INSERT INTO sys_tenant (id, code, name, status, require_mfa, max_users)
                VALUES (?, ?, ?, 1, 0, 50)
                """, tenantId, tenantCode, companyName);
        long userId = tenantId + 1;
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, status, must_change_password)
                VALUES (?, ?, ?, ?, '跨租户测试员', 1, 0)
                """, userId, tenantId, username, passwordEncoder.encode(password));

        // 1) Public lookup requires no Authorization header and finds only this non-default tenant.
        mvc.perform(get("/api/v1/public/tenant/lookup").param("username", username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].code").value(tenantCode))
                .andExpect(jsonPath("$.data[0].name").value(companyName));

        // Nonexistent username -> empty list, still code 0000 (does not 500).
        mvc.perform(get("/api/v1/public/tenant/lookup").param("username", "no_such_user_" + suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.length()").value(0));

        // 2) Login WITHOUT tenantCode must auto-resolve the non-default tenant.
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password, "rememberMe", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject("SELECT last_login_at FROM sys_user WHERE id = ?", Object.class, userId))
                .isNotNull();

        // 3) Explicit tenantCode login also works (what older backend clients send).
        jdbc.update("UPDATE sys_user SET last_login_at = NULL WHERE id = ?", userId);
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password,
                                "tenantCode", tenantCode, "rememberMe", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(body);
        assertThat(node.path("data").path("token").asText()).isNotBlank();
    }

    @Test
    void explicitTenantWrongPasswordLocksExactlyAtFiveAndTokenCarriesTenantCode() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tenantCode = "lock" + suffix;
        String username = "lockuser" + suffix;
        String password = "RightPass@" + suffix;

        long tenantId = (System.nanoTime() & 0xffffffffffL) + 6500000000000L;
        jdbc.update("""
                INSERT INTO sys_tenant (id, code, name, status, require_mfa, max_users)
                VALUES (?, ?, ?, 1, 0, 50)
                """, tenantId, tenantCode, "锁定测试企业" + suffix);
        long userId = tenantId + 5;
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, status, must_change_password)
                VALUES (?, ?, ?, ?, '锁定测试员', 1, 0)
                """, userId, tenantId, username, passwordEncoder.encode(password));

        String lockKey = tenantCode + ":" + username;
        var ipKeys = redis.keys("huagong:auth:ipfail:*");
        if (ipKeys != null && !ipKeys.isEmpty()) redis.delete(ipKeys);
        try {
            // First 4 wrong passwords with explicit tenantCode: all A0401, not locked yet.
            for (int i = 1; i <= 4; i++) {
                mvc.perform(post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "userName", username, "password", "Wrong_" + i,
                                        "tenantCode", tenantCode))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value("A0401"));
            }
            assertThat(loginAttemptService.isLocked(lockKey)).isFalse();

            // 5th wrong password records the 5th failure and arms the lock (this attempt itself reports A0401).
            mvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userName", username, "password", "Wrong_5",
                                    "tenantCode", tenantCode))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("A0401"));
            assertThat(loginAttemptService.isLocked(lockKey)).isTrue();

            // From now on (incl. 6th attempt with the right password) login is refused with lockout message.
            mvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userName", username, "password", password,
                                    "tenantCode", tenantCode))))
                    .andExpect(jsonPath("$.code").value("A0403"));

            // Clear lock, then log in normally and verify cross-tenant token works on getUserInfo
            // and exposes tenantCode (which the App saves for future logins).
            loginAttemptService.onSuccess(lockKey);
            String okBody = mvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userName", username, "password", password,
                                    "tenantCode", tenantCode))))
                    .andExpect(jsonPath("$.code").value("0000"))
                    .andReturn().getResponse().getContentAsString();
            String token = objectMapper.readTree(okBody).path("data").path("token").asText();
            mvc.perform(get("/api/v1/auth/getUserInfo").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0000"))
                    .andExpect(jsonPath("$.data.userName").value(username))
                    .andExpect(jsonPath("$.data.tenantCode").value(tenantCode));
        } finally {
            loginAttemptService.onSuccess(lockKey);
            var keysAfter = redis.keys("huagong:auth:ipfail:*");
            if (keysAfter != null && !keysAfter.isEmpty()) redis.delete(keysAfter);
        }
    }

    @Test
    void sameUsernameInDefaultAndCompanyTenantPicksMatchingPasswordTenant() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tenantCode = "duo" + suffix;
        String username = "sameuser" + suffix;
        String companyPassword = "CompanyPass@" + suffix;

        long tenantId = (System.nanoTime() & 0xffffffffffL) + 6000000000000L;
        jdbc.update("""
                INSERT INTO sys_tenant (id, code, name, status, require_mfa, max_users)
                VALUES (?, ?, ?, 1, 0, 50)
                """, tenantId, tenantCode, "双租户企业" + suffix);

        // Same username in default tenant with a DIFFERENT password.
        long defaultUserId = tenantId + 10;
        long companyUserId = tenantId + 11;
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, status, must_change_password)
                VALUES (?, 1, ?, ?, '默认租户同名', 1, 0)
                """, defaultUserId, username, passwordEncoder.encode("DefaultPass@" + suffix));
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, status, must_change_password)
                VALUES (?, ?, ?, ?, '企业租户同名', 1, 0)
                """, companyUserId, tenantId, username, passwordEncoder.encode(companyPassword));

        // Public lookup sees BOTH active tenants; client can auto-select by password or offer company buttons.
        mvc.perform(get("/api/v1/public/tenant/lookup").param("username", username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.length()").value(2));

        // Password matching company tenant logs into company tenant WITHOUT tenantCode.
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", companyPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject("SELECT last_login_at FROM sys_user WHERE id = ?", Object.class, companyUserId))
                .isNotNull();
        assertThat(jdbc.queryForObject("SELECT last_login_at FROM sys_user WHERE id = ?", Object.class, defaultUserId))
                .isNull();
    }
}
