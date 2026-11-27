package com.huagong.erp.platform.finance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BankChannelTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static HttpServer server;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String bankAccountId;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        String body = """
                {"data":{"transactions":[
                  {"externalId":"T1","transactionDate":"2027-08-01","direction":"IN","amount":500,
                   "counterparty":"Bank Customer","summary":"Sync receipt"},
                  {"externalId":"T2","transactionDate":"2027-08-02","direction":"OUT","amount":100,
                   "counterparty":"Bank Supplier","summary":"Sync payment"}
                ]}}
                """;
        server.createContext("/sync", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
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
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
        bankAccountId = postForId("/api/v1/finance/bank-accounts", Map.of(
                "name", "直连账户_" + suffix(),
                "accountNo", "6333" + suffix(),
                "bankName", "直连银行",
                "glAccountCode", "1002",
                "openingBalance", BigDecimal.ZERO,
                "status", 1));
    }

    @Test
    void syncsTransactionsIdempotently() throws Exception {
        String channelId = postForId("/api/v1/finance/bank-channels", Map.of(
                "name", "测试银企直连",
                "bankAccountId", bankAccountId,
                "provider", "GENERIC",
                "apiUrl", "http://127.0.0.1:" + server.getAddress().getPort() + "/sync",
                "appKey", "demo-key",
                "appSecret", "demo-secret",
                "enabled", 1));
        mvc.perform(post("/api/v1/finance/bank-channels/" + channelId + "/sync")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.imported").value(2))
                .andExpect(jsonPath("$.data.skipped").value(0));

        JsonNode page = getJson("/api/v1/finance/bank-recon/statements",
                "bankAccountId", bankAccountId, "size", "10").path("data");
        assertThat(page.path("total").asInt()).isEqualTo(2);
        assertThat(page.path("records").get(0).path("externalId").asText()).isNotBlank();

        mvc.perform(post("/api/v1/finance/bank-channels/" + channelId + "/sync")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.imported").value(0))
                .andExpect(jsonPath("$.data.skipped").value(2));

        JsonNode channel = getJson("/api/v1/finance/bank-channels", "size", "10")
                .path("data").path("records").get(0);
        assertThat(channel.path("lastSyncAt").isNull()).isFalse();

        mvc.perform(put("/api/v1/finance/bank-channels/" + channelId)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "停用直连",
                                "bankAccountId", bankAccountId,
                                "apiUrl", "http://127.0.0.1:" + server.getAddress().getPort() + "/sync",
                                "enabled", 0))))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/finance/bank-channels/" + channelId + "/sync")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private JsonNode getJson(String url, String... params) throws Exception {
        var request = get(url).header(AUTH, "Bearer " + token);
        for (int i = 0; i + 1 < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        String response = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
