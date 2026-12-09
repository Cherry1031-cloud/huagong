package com.huagong.erp.platform.integration;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.approval.entity.SysApprovalFlow;
import com.huagong.erp.platform.approval.entity.SysApprovalFlowStep;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowStepMapper;
import com.huagong.erp.platform.integration.webhook.entity.SysWebhook;
import com.huagong.erp.platform.integration.webhook.mapper.SysWebhookMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.approval.enabled=true", "app.webhook.allow-private=true"})
@AutoConfigureMockMvc
@Transactional
class WebhookTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final AtomicReference<String> LAST_BODY = new AtomicReference<>("");
    private static HttpServer server;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysWebhookMapper webhookMapper;

    @Autowired
    private SysApprovalFlowMapper flowMapper;

    @Autowired
    private SysApprovalFlowStepMapper flowStepMapper;

    private String token;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/hook", exchange -> {
            LAST_BODY.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
        webhookMapper.delete(Wrappers.<SysWebhook>lambdaQuery());
        flowMapper.delete(Wrappers.<SysApprovalFlow>lambdaQuery());
        flowStepMapper.delete(Wrappers.<SysApprovalFlowStep>lambdaQuery());
        LAST_BODY.set("");
    }

    @Test
    void sendsTestMessageToConfiguredWebhook() throws Exception {
        String webhookId = createWebhook();
        LAST_BODY.set("");
        mvc.perform(post("/api/v1/system/webhooks/" + webhookId + "/test")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(LAST_BODY.get()).contains("TEST").contains("测试通知");
    }

    @Test
    void notifiesApprovalPendingEvent() throws Exception {
        createWebhook();
        createFlow();
        LAST_BODY.set("");
        String expenseId = postForId("/api/v1/finance/expenses", Map.of(
                "title", "差旅审批_" + suffix(),
                "payee", "系统管理员",
                "items", List.of(Map.of(
                        "category", "TRAVEL",
                        "amount", new BigDecimal("260")))));
        mvc.perform(post("/api/v1/finance/expenses/" + expenseId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String body = LAST_BODY.get();
        assertThat(body).contains("APPROVAL_PENDING").contains("待审批").contains("260");
    }

    private String createWebhook() throws Exception {
        return postForId("/api/v1/system/webhooks", Map.of(
                "name", "测试机器人_" + suffix(),
                "channel", "GENERIC",
                "webhookUrl", "http://127.0.0.1:" + server.getAddress().getPort() + "/hook",
                "events", "APPROVAL_PENDING,TEST",
                "enabled", 1));
    }

    private void createFlow() throws Exception {
        mvc.perform(post("/api/v1/approval-flows")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "EXPENSE_REIMBURSEMENT",
                                "name", "Webhook 审批_" + suffix(),
                                "minAmount", 0,
                                "enabled", 1,
                                "steps", List.of(Map.of("roleCode", "R_ADMIN"))))))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
