package com.huagong.erp.platform.auth;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.auth.mfa.service.TotpService;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MfaTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String PASSWORD = "Mfa@12345";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TotpService totpService;

    @Test
    void requiresSecondFactorAfterEnablingMfa() throws Exception {
        String username = createUser();
        String accessToken = login(username, PASSWORD).path("token").asText();

        JsonNode setup = postForData("/api/v1/auth/mfa/setup", accessToken, Map.of());
        String secret = setup.path("secret").asText();
        assertThat(secret).hasSizeGreaterThanOrEqualTo(16);
        assertThat(setup.path("otpauthUri").asText()).startsWith("otpauth://totp/");

        JsonNode enabled = postForData("/api/v1/auth/mfa/enable", accessToken,
                Map.of("code", currentCode(secret), "password", PASSWORD));
        assertThat(enabled.path("codes").size()).isEqualTo(10);

        JsonNode challenge = login(username, PASSWORD);
        assertThat(challenge.path("mfaRequired").asBoolean()).isTrue();
        assertThat(challenge.path("token").isMissingNode()).isTrue();
        String mfaToken = challenge.path("mfaToken").asText();
        assertThat(mfaToken).isNotBlank();

        // A challenge token must never be accepted as an access token.
        mvc.perform(get("/api/v1/auth/getUserInfo").header(AUTH, "Bearer " + mfaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("8888"));

        JsonNode verified = postForData("/api/v1/auth/mfa/verify", null,
                Map.of("mfaToken", mfaToken, "code", currentCode(secret)));
        assertThat(verified.path("token").asText()).isNotBlank();
        assertThat(verified.path("refreshToken").asText()).isNotBlank();

        // The challenge token is single-use.
        mvc.perform(post("/api/v1/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mfaToken", mfaToken, "code", currentCode(secret)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("8888"));
    }

    @Test
    void recoveryCodeIsSingleUseAndDisableRestoresPasswordOnlyLogin() throws Exception {
        String username = createUser();
        String accessToken = login(username, PASSWORD).path("token").asText();
        String secret = postForData("/api/v1/auth/mfa/setup", accessToken, Map.of())
                .path("secret").asText();
        JsonNode codes = postForData("/api/v1/auth/mfa/enable", accessToken,
                Map.of("code", currentCode(secret), "password", PASSWORD)).path("codes");
        String recoveryCode = codes.get(0).asText();

        String challengeToken = login(username, PASSWORD).path("mfaToken").asText();
        JsonNode verified = postForData("/api/v1/auth/mfa/verify", null,
                Map.of("mfaToken", challengeToken, "code", recoveryCode));
        assertThat(verified.path("token").asText()).isNotBlank();
        String verifiedToken = verified.path("token").asText();

        String secondToken = login(username, PASSWORD).path("mfaToken").asText();
        mvc.perform(post("/api/v1/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mfaToken", secondToken, "code", recoveryCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0401"));

        postForData("/api/v1/auth/mfa/disable", verifiedToken, Map.of(
                "password", PASSWORD, "code", currentCode(secret)));

        JsonNode plainLogin = login(username, PASSWORD);
        assertThat(plainLogin.path("token").asText()).isNotBlank();
        assertThat(plainLogin.path("mfaRequired").isMissingNode()).isTrue();
    }

    @Test
    void rejectsWrongCodeAndRequiresSetupBeforeEnable() throws Exception {
        String username = createUser();
        String accessToken = login(username, PASSWORD).path("token").asText();

        mvc.perform(post("/api/v1/auth/mfa/enable")
                        .header(AUTH, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", "123456", "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));

        String secret = postForData("/api/v1/auth/mfa/setup", accessToken, Map.of())
                .path("secret").asText();
        mvc.perform(post("/api/v1/auth/mfa/enable")
                        .header(AUTH, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", currentCode(secret), "password", "wrong-password"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));

        String wrongCode = String.format("%06d", (Integer.parseInt(currentCode(secret)) + 1) % 1_000_000);
        mvc.perform(post("/api/v1/auth/mfa/enable")
                        .header(AUTH, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", wrongCode, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    @Test
    void adminCanResetLostMfaDevice() throws Exception {
        String username = createUser();
        String accessToken = login(username, PASSWORD).path("token").asText();
        String secret = postForData("/api/v1/auth/mfa/setup", accessToken, Map.of())
                .path("secret").asText();
        postForData("/api/v1/auth/mfa/enable", accessToken, Map.of("code", currentCode(secret), "password", PASSWORD));

        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username));
        String adminToken = login("admin", "Admin@123").path("token").asText();

        mvc.perform(delete("/api/v1/system/users/" + user.getId() + "/mfa")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(login(username, PASSWORD).path("token").asText()).isNotBlank();
    }

    @Test
    void tenantRequiringMfaBlocksBusinessApisUntilEnrollment() throws Exception {
        String platformToken = login("admin", "Admin@123").path("token").asText();
        String code = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        mvc.perform(post("/api/v1/system/tenants")
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "强制2FA租户_" + suffix(),
                                "adminUsername", "admin",
                                "adminPassword", "Admin@123",
                                "requireMfa", true,
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode loginData = loginData(code, "admin", "Admin@123");
        assertThat(loginData.path("mfaSetupRequired").asBoolean()).isTrue();
        String token = loginData.path("token").asText();

        mvc.perform(get("/api/v1/auth/profile").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(get("/api/v1/crm/customers").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0411"));

        String secret = postForData("/api/v1/auth/mfa/setup", token, Map.of())
                .path("secret").asText();
        postForData("/api/v1/auth/mfa/enable", token, Map.of(
                "code", currentCode(secret), "password", "Admin@123"));

        mvc.perform(get("/api/v1/crm/customers").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode loginData(String tenantCode, String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password, "tenantCode", tenantCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private String createUser() {
        String username = "mfa_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setStatus(1);
        userMapper.insert(user);
        return username;
    }

    private JsonNode login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private JsonNode postForData(String url, String token, Map<String, Object> body) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
        if (token != null) {
            request = request.header(AUTH, "Bearer " + token);
        }
        String response = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private String currentCode(String secret) {
        return String.format("%06d", totpService.generate(secret, Instant.now().getEpochSecond() / 30));
    }
}
