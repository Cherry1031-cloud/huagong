package com.huagong.erp.platform.crm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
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

    private String createCustomer(String name) throws Exception {
        String response = mvc.perform(post("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name, "type", "COMPANY", "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String createFollowUp(String customerId, String content, String nextTime) throws Exception {
        String response = mvc.perform(post("/api/v1/crm/follow-ups")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "type", "PHONE",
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
