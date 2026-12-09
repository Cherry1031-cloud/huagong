package com.huagong.erp.platform.auth;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.huagong.erp.platform.auth.security.JwtService jwtService;

    @Test
    void newUserMustChangePasswordBeforeUsingBusinessApis() throws Exception {
        String adminToken = loginToken("admin", "Admin@123");
        String username = "force_" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8);

        mvc.perform(post("/api/v1/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", "Init@12345",
                                "realName", "首次登录用户",
                                "roleIds", java.util.List.of(4),
                                "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        String token = loginToken(username, "Init@12345");
        mvc.perform(get("/api/v1/crm/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0412"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/auth/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "Init@12345",
                                "newPassword", "Changed@12345"))))
                .andExpect(jsonPath("$.code").value("0000"));

        String changed = loginToken(username, "Changed@12345");
        mvc.perform(get("/api/v1/crm/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + changed))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private String loginToken(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void loginThenLoadUserInfoAndRefresh() throws Exception {
        String loginBody = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName":"admin","password":"Admin@123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode data = objectMapper.readTree(loginBody).path("data");
        String token = data.path("token").asText();
        String refreshToken = data.path("refreshToken").asText();

        mvc.perform(get("/api/v1/auth/getUserInfo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.userName").value("admin"))
                .andExpect(jsonPath("$.data.roles[0]").value("R_SUPER"))
                .andExpect(jsonPath("$.data.buttons").isArray());

        mvc.perform(post("/api/v1/auth/refreshToken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    void rejectsWrongPasswordWithUniformEnvelope() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName":"admin","password":"wrong-password"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0401"))
                .andExpect(jsonPath("$.msg").value("用户名或密码错误"));
    }

    @Test
    void rememberMeExtendsRefreshTokenLifetime() throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName":"admin","password":"Admin@123","rememberMe":true}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String refreshToken = objectMapper.readTree(body).path("data").path("refreshToken").asText();

        var claims = jwtService.parse(refreshToken);
        assertThat(claims.get("remember", Boolean.class)).isTrue();
        long days = ChronoUnit.DAYS.between(
                claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant());
        assertThat(days).isBetween(29L, 30L);
    }

    @Test
    void updatesOwnProfile() throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName":"admin","password":"Admin@123"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(body).path("data").path("token").asText();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/auth/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"realName":"系统管理员","nickname":"平台运维",
                                 "phone":"13800000000","email":"admin@example.com"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.realName").value("系统管理员"))
                .andExpect(jsonPath("$.data.nickname").value("平台运维"))
                .andExpect(jsonPath("$.data.phone").value("13800000000"))
                .andExpect(jsonPath("$.data.email").value("admin@example.com"));
    }

    @Test
    void requiresATokenForUserInfo() throws Exception {
        mvc.perform(get("/api/v1/auth/getUserInfo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("8888"));
    }

    @Test
    void returnsCurrentUserProfile() throws Exception {
        String loginBody = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName":"admin","password":"Admin@123"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = objectMapper.readTree(loginBody).path("data").path("token").asText();

        mvc.perform(get("/api/v1/auth/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.username").value("admin"))
                .andExpect(jsonPath("$.data.deptName").value("总经办"))
                .andExpect(jsonPath("$.data.roles[0].code").value("R_SUPER"));
    }

    @Test
    void differentRolesReceiveDifferentPermissions() throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName":"sales01","password":"Admin@123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String token = objectMapper.readTree(body).path("data").path("token").asText();

        mvc.perform(get("/api/v1/auth/getUserInfo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.roles[0]").value("R_SALES"))
                .andExpect(jsonPath("$.data.buttons").isNotEmpty());
    }
}
