package com.huagong.erp.platform.common;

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

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IdempotencyTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.huagong.erp.common.idempotency.IdempotencyService idempotencyService;

    private String token;
    private String productId;
    private String warehouseId;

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
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "幂等产品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("5"), "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "ID_" + suffix(), "name", "幂等仓_" + suffix(), "status", 1));
    }

    @Test
    void rejectsDuplicateRequestWithSameKeyAndReleasesOnFailure() throws Exception {
        String remark = "幂等测试_" + suffix();
        Map<String, Object> payload = Map.of(
                "warehouseId", warehouseId,
                "remark", remark,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("2"),
                        "unitPrice", new BigDecimal("5"))));
        String key = "idem-" + suffix();

        assertThat(postWithKey(key, payload).path("code").asText()).isEqualTo("0000");
        // Completed idempotency keys answer success idempotently (client lost response can dequeue),
        // while still never executing the business write twice.
        assertThat(postWithKey(key, payload).path("code").asText()).isEqualTo("0000");

        JsonNode page = getJson("/api/v1/inventory/stock-ins", "keyword", remark);
        assertThat(page.path("data").path("total").asInt()).isEqualTo(1);

        // In-flight keys (request still executing, not completed) must be rejected with conflict.
        String inflightKey = "inflight-" + suffix();
        assertThat(idempotencyService.acquire("1000:" + inflightKey)).isTrue();
        try {
            assertThat(postWithKey(inflightKey, Map.of(
                    "warehouseId", warehouseId, "remark", remark + "-inflight",
                    "items", List.of(Map.of("productId", productId,
                            "quantity", new BigDecimal("2"), "unitPrice", new BigDecimal("5")))))
                    .path("code").asText()).isEqualTo("A0409");
            assertThat(getJson("/api/v1/inventory/stock-ins", "keyword", remark + "-inflight")
                    .path("data").path("total").asInt()).isZero();
        } finally {
            idempotencyService.release("1000:" + inflightKey);
        }

        String retryKey = "retry-" + suffix();
        String retryRemark = remark + "-retry";
        Map<String, Object> invalid = Map.of(
                "warehouseId", warehouseId,
                "remark", retryRemark,
                "items", List.of());
        Map<String, Object> retryPayload = Map.of(
                "warehouseId", warehouseId,
                "remark", retryRemark,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("2"),
                        "unitPrice", new BigDecimal("5"))));
        assertThat(postWithKey(retryKey, invalid).path("code").asText()).isEqualTo("A0400");
        assertThat(postWithKey(retryKey, retryPayload).path("code").asText()).isEqualTo("0000");
        assertThat(getJson("/api/v1/inventory/stock-ins", "keyword", retryRemark)
                .path("data").path("total").asInt()).isEqualTo(1);
    }

    @Test
    void allowsRequestsWithoutIdempotencyKey() throws Exception {
        String remark = "无键测试_" + suffix();
        Map<String, Object> payload = Map.of(
                "warehouseId", warehouseId,
                "remark", remark,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("1"))));
        postWithoutKey(payload);
        postWithoutKey(payload);
        assertThat(getJson("/api/v1/inventory/stock-ins", "keyword", remark)
                .path("data").path("total").asInt()).isEqualTo(2);
    }

    private JsonNode postWithKey(String key, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post("/api/v1/inventory/stock-ins")
                        .header(AUTH, "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private void postWithoutKey(Map<String, Object> body) throws Exception {
        mvc.perform(post("/api/v1/inventory/stock-ins")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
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

    private JsonNode getJson(String url, String... params) throws Exception {
        var request = get(url).header(AUTH, "Bearer " + token);
        for (int i = 0; i + 1 < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        String response = mvc.perform(request)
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
