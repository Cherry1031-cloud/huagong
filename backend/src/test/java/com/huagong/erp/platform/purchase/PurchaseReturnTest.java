package com.huagong.erp.platform.purchase;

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
class PurchaseReturnTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String supplierId;
    private String productId;
    private String warehouseId;
    private String orderId;
    private String orderCode;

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
        supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "退货供应商_" + suffix(), "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "退货产品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("50"), "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "RT_" + suffix(), "name", "退货仓_" + suffix(), "status", 1));
        orderId = postForId("/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("warehouseId", warehouseId))))
                .andExpect(jsonPath("$.code").value("0000"));
        orderCode = getJson("/api/v1/purchase/orders/" + orderId).path("data").path("code").asText();
        // The payable is created by the purchase invoice.
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE",
                "invoiceType", "NORMAL",
                "invoiceNo", "PINV-" + suffix(),
                "partnerId", supplierId,
                "purchaseOrderId", orderId,
                "invoiceDate", "2026-12-10",
                "totalAmount", new BigDecimal("500"),
                "taxRate", new BigDecimal("0.13")));
    }

    @Test
    void returnsStockAndReducesPayable() throws Exception {
        String returnId = postForId("/api/v1/purchase/returns", Map.of(
                "supplierId", supplierId,
                "purchaseOrderId", orderId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("2"),
                        "unitPrice", new BigDecimal("50")))));
        JsonNode detail = getJson("/api/v1/purchase/returns/" + returnId).path("data");
        assertThat(detail.path("code").asText()).startsWith("CT");
        assertThat(detail.path("status").asText()).isEqualTo("DRAFT");
        assertThat(detail.path("purchaseOrderCode").asText()).isEqualTo(orderCode);

        mvc.perform(post("/api/v1/purchase/returns/" + returnId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(stock()).isEqualByComparingTo("8");
        assertThat(payableTotal()).isEqualByComparingTo("400");

        String overId = postForId("/api/v1/purchase/returns", Map.of(
                "supplierId", supplierId,
                "purchaseOrderId", orderId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("20"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/returns/" + overId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stock()).isEqualByComparingTo("8");
        assertThat(payableTotal()).isEqualByComparingTo("400");
    }

    @Test
    void cumulativeReturnsCannotExceedReceivedQuantity() throws Exception {
        String first = postForId("/api/v1/purchase/returns", Map.of(
                "supplierId", supplierId,
                "purchaseOrderId", orderId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("6"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/returns/" + first + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(stock()).isEqualByComparingTo("4");

        String second = postForId("/api/v1/purchase/returns", Map.of(
                "supplierId", supplierId,
                "purchaseOrderId", orderId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("6"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/returns/" + second + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stock()).isEqualByComparingTo("4");
        assertThat(payableTotal()).isEqualByComparingTo("200");
    }

    @Test
    void returnsWithoutOrderDoNotTouchPayable() throws Exception {
        String returnId = postForId("/api/v1/purchase/returns", Map.of(
                "supplierId", supplierId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("1"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/returns/" + returnId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(stock()).isEqualByComparingTo("9");
        assertThat(payableTotal()).isEqualByComparingTo("500");
    }

    private BigDecimal stock() throws Exception {
        JsonNode page = getJson("/api/v1/inventory/stocks",
                "productId", productId, "warehouseId", warehouseId);
        JsonNode records = page.path("data").path("records");
        return records.isEmpty() ? BigDecimal.ZERO : records.get(0).path("quantity").decimalValue();
    }

    private BigDecimal payableTotal() throws Exception {
        JsonNode page = getJson("/api/v1/finance/payables", "keyword", orderCode);
        JsonNode records = page.path("data").path("records");
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode record : records) {
            total = total.add(record.path("totalAmount").decimalValue());
        }
        return total;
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
