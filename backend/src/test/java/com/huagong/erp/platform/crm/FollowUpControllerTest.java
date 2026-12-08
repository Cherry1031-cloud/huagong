package com.huagong.erp.platform.crm;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FollowUpControllerTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    @BeforeEach
    void loginAsAdmin() throws Exception {
        adminToken = login("admin", "Admin@123");
    }

    @Test
    void managesFollowUpsAndReminders() throws Exception {
        String customerId = createCustomer("跟进客户_" + suffix());
        String today = LocalDateTime.now().withNano(0).format(FORMAT);
        String yesterday = LocalDateTime.now().minusDays(1).withNano(0).format(FORMAT);

        String todayFollowUp = createFollowUp(customerId, "今日电话沟通", today);

        JsonNode page = getJson("/api/v1/crm/customers/" + customerId + "/follow-ups", adminToken);
        assertThat(page.path("data").path("total").asInt()).isEqualTo(1);
        assertThat(page.path("data").path("records").get(0).path("content").asText())
                .isEqualTo("今日电话沟通");

        JsonNode todayReminders = getJson("/api/v1/crm/follow-ups/reminders?scope=TODAY", adminToken);
        assertThat(todayReminders.path("data").path("records").toString()).contains("今日电话沟通");

        String overdueFollowUp = createFollowUp(customerId, "逾期跟进", yesterday);
        JsonNode overdue = getJson("/api/v1/crm/follow-ups/reminders?scope=OVERDUE", adminToken);
        assertThat(overdue.path("data").path("records").toString()).contains("逾期跟进");

        mvc.perform(put("/api/v1/crm/follow-ups/" + todayFollowUp)
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "type", "VISIT",
                                "content", "改为拜访",
                                "nextTime", today))))
                .andExpect(jsonPath("$.code").value("0000"));

        page = getJson("/api/v1/crm/customers/" + customerId + "/follow-ups", adminToken);
        assertThat(page.path("data").path("records").toString()).contains("改为拜访");

        mvc.perform(delete("/api/v1/crm/follow-ups/" + overdueFollowUp)
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        page = getJson("/api/v1/crm/customers/" + customerId + "/follow-ups", adminToken);
        assertThat(page.path("data").path("total").asInt()).isEqualTo(1);
    }

    @Test
    void reportsDailyWorkLogWithIntentCustomers() throws Exception {
        String high = createCustomer("高意向客户_" + suffix(), "HIGH");
        String normal = createCustomer("普通客户_" + suffix(), null);
        String today = LocalDateTime.now().withNano(0).format(FORMAT);

        createFollowUp(high, "上门拜访", today, "VISIT");
        createFollowUp(high, "电话回访", today, "PHONE");
        createFollowUp(normal, "微信沟通", today, "WECHAT");

        String date = java.time.LocalDate.now().toString();
        JsonNode report = getJson("/api/v1/crm/work-logs?date=" + date + "&size=50", adminToken);
        JsonNode summary = report.path("data").path("summary");
        assertThat(summary.path("followUpCount").asLong()).isGreaterThanOrEqualTo(3);
        assertThat(summary.path("visitCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(summary.path("customerCount").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(summary.path("highIntentCustomerCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(summary.path("newCustomerCount").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(summary.path("date").asText()).isEqualTo(date);

        String records = report.path("data").path("records").path("records").toString();
        assertThat(records).contains("上门拜访").contains("HIGH").contains("高意向客户");

        JsonNode employees = report.path("data").path("employees");
        assertThat(employees.isArray()).isTrue();
        assertThat(employees.size()).isGreaterThanOrEqualTo(1);
        assertThat(employees.get(0).path("followUpCount").asLong()).isGreaterThanOrEqualTo(3);
        assertThat(summary.path("contractCount").asLong()).isGreaterThanOrEqualTo(0);

        JsonNode visits = getJson("/api/v1/crm/work-logs?date=" + date + "&type=VISIT&size=50", adminToken);
        String visitRecords = visits.path("data").path("records").path("records").toString();
        assertThat(visitRecords).contains("上门拜访");
        assertThat(visitRecords).doesNotContain("微信沟通");
    }

    private String createCustomer(String name) throws Exception {
        return createCustomer(name, null);
    }

    private String createCustomer(String name, String intentLevel) throws Exception {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("name", name);
        body.put("type", "COMPANY");
        body.put("status", 1);
        if (intentLevel != null) {
            body.put("intentLevel", intentLevel);
        }
        String response = mvc.perform(post("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String createFollowUp(String customerId, String content, String nextTime) throws Exception {
        return createFollowUp(customerId, content, nextTime, "PHONE");
    }

    private String createFollowUp(String customerId, String content, String nextTime,
                                  String type) throws Exception {
        String response = mvc.perform(post("/api/v1/crm/follow-ups")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "type", type,
                                "content", content,
                                "nextTime", nextTime))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private JsonNode getJson(String url, String token) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
