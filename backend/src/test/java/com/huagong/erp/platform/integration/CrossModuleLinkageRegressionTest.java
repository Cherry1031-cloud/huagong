package com.huagong.erp.platform.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.approval.enabled=true")
@AutoConfigureMockMvc
@Transactional
class CrossModuleLinkageRegressionTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void employeeSelfAttendanceApplyToApprovalToClockAndDailySettlementLoopWorks() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long userId = createUserWithRole("link_sales", "R_SALES");
        String userToken = loginUsername(userId);

        // Employee holds NO hr:attendance:update admin permission (verified via getUserInfo buttons).
        List<String> buttons = objectMapper.convertValue(
                getJson(userToken, "/api/v1/auth/getUserInfo").path("data").path("buttons"),
                objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        assertThat(buttons).doesNotContain("hr:attendance:update");

        // All self-service GET endpoints succeed with plain login.
        for (String url : List.of(
                "/api/v1/hr/attendance/clock/status",
                "/api/v1/hr/attendance/clocks/mine",
                "/api/v1/hr/attendance/mine/summary",
                "/api/v1/hr/attendance/mine/calendar",
                "/api/v1/hr/attendance/applies/my")) {
            getJson(userToken, url); // asserts HTTP 200 + code 0000
        }

        // Submit a MAKEUP application on the next valid workday (skips weekends/holidays).
        LocalDate targetDate = null;
        Long applyId = null;
        for (int offset = 1; offset <= 15; offset++) {
            LocalDate candidate = LocalDate.now().plusDays(offset);
            DayOfWeek dow = candidate.getDayOfWeek();
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) continue;
            Long holidays = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM hr_holiday WHERE holiday_date = ? AND deleted_at IS NULL", Long.class, candidate);
            if (holidays != null && holidays > 0) continue;
            JsonNode res = tryPost(userToken, "/api/v1/hr/attendance/applies", Map.of(
                    "applyType", "MAKEUP", "applyDate", candidate.toString(), "slotNo", 1,
                    "clockType", "IN", "startTime", candidate + "T09:00:00",
                    "reason", "联动闭环测试补卡"));
            if ("0000".equals(res.path("code").asText())) {
                targetDate = candidate;
                applyId = res.path("data").path("id").asLong();
                break;
            }
        }
        assertThat(applyId).as("a workday makeup application should be created").isNotNull();
        assertThat(targetDate).isNotNull();

        List<Long> instanceRows = jdbc.queryForList(
                "SELECT id FROM sys_approval_instance WHERE biz_type = 'ATTENDANCE_APPLY' AND biz_id = ? AND status = 'PENDING'",
                Long.class, applyId);
        assertThat(instanceRows).hasSize(1);

        // Boss/admin approves -> ApprovalService publishes ApprovalDecidedEvent -> AttendanceApplyService writes clock row.
        mvc.perform(post("/api/v1/approvals/" + instanceRows.get(0) + "/approve")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "同意补卡"))))
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(jdbc.queryForObject("SELECT status FROM hr_attendance_apply WHERE id = ?", String.class, applyId))
                .isEqualTo("APPROVED");
        Integer clockCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM hr_attendance_clock WHERE user_id = ? AND work_date = ? AND deleted_at IS NULL",
                Integer.class, userId, targetDate);
        assertThat(clockCount).isNotNull().isGreaterThanOrEqualTo(1);
        Integer dayCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM hr_attendance_day WHERE user_id = ? AND work_date = ? AND deleted_at IS NULL",
                Integer.class, userId, targetDate);
        assertThat(dayCount).isNotNull().isEqualTo(1);
    }

    @Test
    void loginOnlyOptionsDoNotRequireAdminPermsAndDoNotLeakSensitiveFields() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long salesId = createUserWithRole("link_opt_sales", "R_SALES");
        String salesToken = loginUsername(salesId);
        Long financeId = createUserWithRole("link_opt_fin", "R_FINANCE");
        String financeToken = loginUsername(financeId);

        // Sales genuinely lacks system:user:query and fin:currency:query on management endpoints
        mvc.perform(get("/api/v1/system/users?current=1&size=1").header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));
        mvc.perform(get("/api/v1/finance/currencies?current=1&size=1").header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));

        // ...but lightweight dropdown endpoints work for both sales and finance.
        JsonNode users = getJson(salesToken, "/api/v1/system/users/options").path("data");
        assertThat(users.isArray()).isTrue();
        assertThat(users.size()).isGreaterThan(0);
        JsonNode sample = users.get(0);
        assertThat(sample.has("id")).isTrue();
        assertThat(sample.has("username")).isTrue();
        assertThat(sample.has("passwordHash")).isFalse();
        assertThat(sample.has("password")).isFalse();
        assertThat(sample.has("phone")).isFalse();

        for (String url : List.of("/api/v1/crm/customers/options", "/api/v1/purchase/suppliers/options")) {
            getJson(salesToken, url);
            getJson(financeToken, url);
        }
        // Currency options work for sales who lacked fin:currency:query
        getJson(salesToken, "/api/v1/finance/currencies/options");

        // Finance (who lacks purchase/customer list permissions in local seed) can still query options.
        getJson(financeToken, "/api/v1/crm/customers/options");
        getJson(financeToken, "/api/v1/purchase/suppliers/options");
    }

    private JsonNode tryPost(String token, String url, Object body) throws Exception {
        String res = mvc.perform(post(url).header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(res);
    }

    private Long createUserWithRole(String prefix, String roleCode) {
        long id = (System.nanoTime() & 0xffffffffL) + 880000000L;
        String username = prefix + "_" + String.valueOf(id).substring(String.valueOf(id).length() - 7);
        String adminHash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = 1000", String.class);
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, dept_id, status, must_change_password)
                VALUES (?, 1, ?, ?, ?, 101, 1, 0)
                """, id, username, adminHash, prefix + "测试");
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE tenant_id = 1 AND code = ? LIMIT 1", Long.class, roleCode);
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)", id, roleId);
        return id;
    }

    private String loginUsername(Long userId) throws Exception {
        String username = jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, userId);
        return login(username, "Admin@123");
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data").path("token").asText();
    }

    private JsonNode getJson(String token, String url) throws Exception {
        String body = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body);
    }
}
