package com.huagong.erp.platform.performance;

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
class CommissionReversalTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String customerId;
    private String productId;
    private String warehouseId;
    private String contractId;
    private String contractCode;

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

        customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "冲回客户_" + suffix(), "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "冲回产品_" + suffix(), "unit", "袋",
                "salePrice", new BigDecimal("100"),
                "purchasePrice", new BigDecimal("60"), "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "CR_" + suffix(), "name", "冲回仓_" + suffix(), "status", 1));
        contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "提成冲回合同_" + suffix(),
                "taxRate", BigDecimal.ZERO,
                "items", List.of(Map.of(
                        "productId", productId,
                        "productName", "冲回产品",
                        "unit", "袋",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "costPrice", new BigDecimal("60")))));
        postExpect("/api/v1/sales/contracts/" + contractId + "/submit", "0000");
        postExpect("/api/v1/sales/contracts/" + contractId + "/activate", "0000");

        String stockInId = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId,
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("60")))));
        postExpect("/api/v1/inventory/stock-ins/" + stockInId + "/confirm", "0000");
        String itemId = getJson("/api/v1/sales/contracts/" + contractId)
                .path("data").path("items").get(0).path("id").asText();
        String deliveryId = postForId("/api/v1/sales/deliveries", Map.of(
                "contractId", contractId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", itemId,
                        "quantity", new BigDecimal("10")))));
        postExpect("/api/v1/sales/deliveries/" + deliveryId + "/confirm", "0000");

        postExpect("/api/v1/sales/contracts/" + contractId + "/complete", "0000");
        contractCode = getJson("/api/v1/sales/contracts/" + contractId).path("data").path("code").asText();
    }

    @Test
    void salesReturnsReduceCommissionAndRecordReversal() throws Exception {
        JsonNode commission = commission();
        assertThat(commission.path("grossProfit").decimalValue()).isEqualByComparingTo("400");
        assertThat(commission.path("originalAmount").decimalValue()).isEqualByComparingTo("12");
        assertThat(commission.path("amount").decimalValue()).isEqualByComparingTo("12");
        assertThat(commission.path("reversedAmount").decimalValue()).isEqualByComparingTo("0");

        returnAndConfirm(new BigDecimal("2"));
        commission = commission();
        assertThat(commission.path("grossProfit").decimalValue()).isEqualByComparingTo("320");
        assertThat(commission.path("amount").decimalValue()).isEqualByComparingTo("9.6");
        assertThat(commission.path("originalAmount").decimalValue()).isEqualByComparingTo("12");
        assertThat(commission.path("reversedAmount").decimalValue()).isEqualByComparingTo("2.4");

        returnAndConfirm(new BigDecimal("3"));
        commission = commission();
        assertThat(commission.path("grossProfit").decimalValue()).isEqualByComparingTo("200");
        assertThat(commission.path("amount").decimalValue()).isEqualByComparingTo("6");
        assertThat(commission.path("reversedAmount").decimalValue()).isEqualByComparingTo("6");

        returnAndConfirm(new BigDecimal("5"));
        commission = commission();
        assertThat(commission.path("grossProfit").decimalValue()).isEqualByComparingTo("0");
        assertThat(commission.path("amount").decimalValue()).isEqualByComparingTo("0");
        assertThat(commission.path("reversedAmount").decimalValue()).isEqualByComparingTo("12");
    }

    private void returnAndConfirm(BigDecimal quantity) throws Exception {
        String returnId = postForId("/api/v1/sales/returns", Map.of(
                "customerId", customerId,
                "contractId", contractId,
                "warehouseId", warehouseId,
                "reason", "提成冲回验证",
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", quantity,
                        "unitPrice", new BigDecimal("100")))));
        postExpect("/api/v1/sales/returns/" + returnId + "/confirm", "0000");
    }

    private JsonNode commission() throws Exception {
        return getJson("/api/v1/performance/commissions", "keyword", contractCode)
                .path("data").path("records").get(0);
    }

    private void postExpect(String url, String code) throws Exception {
        mvc.perform(post(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code));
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
