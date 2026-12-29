package com.huagong.erp.platform.user;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SuperAdminGuardTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void nonSuperAdminCannotResetSuperPasswordOrAssignSuperRole() throws Exception {
        String adminToken = login("admin", "Admin@123");
        // Create a normal user with R_ADMIN role
        long userId = 999000000L + (System.currentTimeMillis() % 99999L);
        String username = "guard_admin_" + (System.currentTimeMillis() % 1000000);
        String hash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = 1000", String.class);
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, dept_id, status, must_change_password)
                VALUES (?, 1, ?, ?, '安全测试员', 101, 1, 0)
                """, userId, username, hash);
        Long roleId = jdbc.queryForObject("SELECT id FROM sys_role WHERE tenant_id = 1 AND code = 'R_ADMIN'", Long.class);
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)", userId, roleId);
        String adminLikeToken = login(username, "Admin@123");

        Long superUserId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username = 'admin' LIMIT 1", Long.class);
        Long superRoleId = jdbc.queryForObject("SELECT id FROM sys_role WHERE tenant_id = 1 AND code = 'R_SUPER'", Long.class);

        // 1) R_ADMIN user cannot reset super admin's password
        mvc.perform(put("/api/v1/system/users/" + superUserId + "/password")
                        .header(AUTH, "Bearer " + adminLikeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("password", "NewPass@12345"))))
                .andExpect(jsonPath("$.code").value("A0403"));

        // 2) R_ADMIN user cannot grant R_SUPER role via create
        mvc.perform(put("/api/v1/system/users/" + userId)
                        .header(AUTH, "Bearer " + adminLikeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "hacker_" + (System.currentTimeMillis() % 100000),
                                "username", "hacker_" + (System.currentTimeMillis() % 100000),
                                "password", "Pass@123456",
                                "realName", "提权测试",
                                "roleIds", List.of(superRoleId)))))
                .andExpect(jsonPath("$.code").value("A0403"));

        // 3) R_ADMIN user cannot disable super admin
        mvc.perform(put("/api/v1/system/users/" + superUserId + "/status")
                        .header(AUTH, "Bearer " + adminLikeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(jsonPath("$.code").value("A0403"));

        // Sanity: real super admin's password hash is unchanged
        String unchangedHash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = ?", String.class, superUserId);
        assertThat(unchangedHash).isEqualTo(hash);
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("userName", username, "password", password))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).path("data").path("token").asText();
    }
}
