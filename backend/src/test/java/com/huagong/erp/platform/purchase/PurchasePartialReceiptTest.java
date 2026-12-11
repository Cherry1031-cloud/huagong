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
class PurchasePartialReceiptTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String supplierId;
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
        supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "分批供应商_" + suffix(), "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "分批产品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("50"), "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "PR_" + suffix(), "name", "分批仓_" + suffix(), "status", 1));
    }

    @Test
    void receivesInBatchesAndAccruesPayable() throws Exception {
        String orderId = postForId("/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode detail = getJson("/api/v1/purchase/orders/" + orderId).path("data");
        String orderCode = detail.path("code").asText();
        String itemId = detail.path("items").get(0).path("id").asText();
        assertThat(detail.path("items").get(0).path("receivedQuantity").decimalValue())
                .isEqualByComparingTo("0");

        String firstCode = receive(orderId, List.of(Map.of(
                "orderItemId", itemId, "quantity", new BigDecimal("4"))));
        assertThat(firstCode).startsWith("RK");
        JsonNode partial = getJson("/api/v1/purchase/orders/" + orderId).path("data");
        assertThat(partial.path("status").asText()).isEqualTo("PARTIALLY_RECEIVED");
        assertThat(partial.path("items").get(0).path("receivedQuantity").decimalValue())
                .isEqualByComparingTo("4");
        assertThat(stock()).isEqualByComparingTo("4");
        // Goods received before the invoice must already accrue AP (provisional).
        assertThat(payableTotal(orderCode)).isEqualByComparingTo("200");
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE",
                "invoiceType", "NORMAL",
                "invoiceNo", "PINV-" + suffix(),
                "partnerId", supplierId,
                "purchaseOrderId", orderId,
                "invoiceDate", "2026-12-10",
                "totalAmount", new BigDecimal("200"),
                "taxRate", new BigDecimal("0.13")));
        assertThat(payableTotal(orderCode)).isEqualByComparingTo("200");

        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "items", List.of(Map.of(
                                        "orderItemId", itemId,
                                        "quantity", new BigDecimal("7")))))))
                .andExpect(jsonPath("$.code").value("A0409"));

        receive(orderId, List.of(Map.of(
                "orderItemId", itemId, "quantity", new BigDecimal("6"))));
        JsonNode received = getJson("/api/v1/purchase/orders/" + orderId).path("data");
        assertThat(received.path("status").asText()).isEqualTo("RECEIVED");
        assertThat(received.path("items").get(0).path("receivedQuantity").decimalValue())
                .isEqualByComparingTo("10");
        assertThat(stock()).isEqualByComparingTo("10");
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE", "invoiceType", "NORMAL",
                "invoiceNo", "PINV2-" + suffix(), "partnerId", supplierId,
                "purchaseOrderId", orderId, "invoiceDate", "2026-12-10",
                "totalAmount", new BigDecimal("300"), "taxRate", new BigDecimal("0.13")));
        assertThat(payableTotal(orderCode)).isEqualByComparingTo("500");
    }

    @Test
    void carriesProvisionalPaymentIntoInvoicePayable() throws Exception {
        String orderId = postForId("/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode detail = getJson("/api/v1/purchase/orders/" + orderId).path("data");
        String orderCode = detail.path("code").asText();
        String itemId = detail.path("items").get(0).path("id").asText();
        receive(orderId, List.of(Map.of(
                "orderItemId", itemId, "quantity", new BigDecimal("10"))));

        JsonNode provisional = payableRow(orderCode);
        assertThat(provisional.path("sourceType").asText()).isEqualTo("PURCHASE_RECEIPT");
        assertThat(provisional.path("totalAmount").decimalValue()).isEqualByComparingTo("500");

        String payableId = provisional.path("id").asText();
        mvc.perform(post("/api/v1/finance/payables/" + payableId + "/payments")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("200"),
                                "payDate", "2026-12-10",
                                "method", "BANK"))))
                .andExpect(jsonPath("$.code").value("0000"));

        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE", "invoiceType", "NORMAL",
                "invoiceNo", "PINV-" + suffix(), "partnerId", supplierId,
                "purchaseOrderId", orderId, "invoiceDate", "2026-12-10",
                "totalAmount", new BigDecimal("500"), "taxRate", new BigDecimal("0.13")));

        JsonNode formal = payableRow(orderCode);
        assertThat(formal.path("sourceType").asText()).isEqualTo("PURCHASE_INVOICE");
        assertThat(formal.path("totalAmount").decimalValue()).isEqualByComparingTo("500");
        assertThat(formal.path("paidAmount").decimalValue()).isEqualByComparingTo("200");
        assertThat(formal.path("status").asText()).isEqualTo("PARTIAL");
    }

    private JsonNode payableRow(String orderCode) throws Exception {
        JsonNode records = getJson("/api/v1/finance/payables", "keyword", orderCode)
                .path("data").path("records");
        assertThat(records.size()).isEqualTo(1);
        return records.get(0);
    }

    private String receive(String orderId, List<Map<String, Object>> items) throws Exception {
        String response = mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "items", items))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private BigDecimal stock() throws Exception {
        JsonNode page = getJson("/api/v1/inventory/stocks",
                "productId", productId, "warehouseId", warehouseId);
        JsonNode records = page.path("data").path("records");
        return records.isEmpty() ? BigDecimal.ZERO : records.get(0).path("quantity").decimalValue();
    }

    private BigDecimal payableTotal(String orderCode) throws Exception {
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
