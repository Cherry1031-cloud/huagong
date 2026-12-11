package com.huagong.erp.platform.finance;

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
import org.springframework.test.web.servlet.ResultActions;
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
class FinanceTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void login() throws Exception {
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
    }

    @Test
    void purchaseReceiptCreatesPayableAndTracksPayments() throws Exception {
        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "财务供应商_" + suffix(), "status", 1));
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "财务测试品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("50"), "status", 1));
        String warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "FW_" + suffix(), "name", "财务仓", "status", 1));

        String orderId = postForId("/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("4"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("warehouseId", warehouseId))))
                .andExpect(jsonPath("$.code").value("0000"));

        String orderCode = getJson("/api/v1/purchase/orders/" + orderId).path("data").path("code").asText();
        // Payables are created by the purchase invoice, not by the receipt.
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE",
                "invoiceType", "NORMAL",
                "invoiceNo", "PINV-" + suffix(),
                "partnerId", supplierId,
                "purchaseOrderId", orderId,
                "invoiceDate", "2026-12-10",
                "totalAmount", new BigDecimal("200"),
                "taxRate", new BigDecimal("0.13")));
        JsonNode page = getJson("/api/v1/finance/payables", "keyword", orderCode);
        assertThat(page.path("data").path("total").asInt()).isEqualTo(1);
        JsonNode payable = page.path("data").path("records").get(0);
        assertThat(payable.path("totalAmount").decimalValue()).isEqualByComparingTo("200");
        assertThat(payable.path("paidAmount").decimalValue()).isEqualByComparingTo("0");
        assertThat(payable.path("outstandingAmount").decimalValue()).isEqualByComparingTo("200");
        assertThat(payable.path("status").asText()).isEqualTo("UNPAID");
        String payableId = payable.path("id").asText();

        pay(payableId, new BigDecimal("50")).andExpect(jsonPath("$.code").value("0000"));
        JsonNode partial = payable(payableId, orderCode);
        assertThat(partial.path("paidAmount").decimalValue()).isEqualByComparingTo("50");
        assertThat(partial.path("status").asText()).isEqualTo("PARTIAL");

        pay(payableId, new BigDecimal("200")).andExpect(jsonPath("$.code").value("A0400"));
        pay(payableId, new BigDecimal("150")).andExpect(jsonPath("$.code").value("0000"));
        JsonNode paid = payable(payableId, orderCode);
        assertThat(paid.path("status").asText()).isEqualTo("PAID");
        assertThat(paid.path("outstandingAmount").decimalValue()).isEqualByComparingTo("0");

        JsonNode records = getJson("/api/v1/finance/payables/" + payableId + "/payments");
        assertThat(records.path("data").size()).isEqualTo(2);

        pay(payableId, new BigDecimal("1")).andExpect(jsonPath("$.code").value("A0409"));
    }

    @Test
    void listsReceivablesAndRegistersReceipt() throws Exception {
        String customerName = "财务客户_" + suffix();
        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", customerName, "type", "COMPANY", "status", 1));
        String contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "财务测试合同",
                "type", "PRODUCT",
                "taxRate", new BigDecimal("0.13"),
                "items", List.of(Map.of(
                        "productName", "服务A",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "taxRate", new BigDecimal("0.13"),
                        "costPrice", new BigDecimal("60")))));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode page = getJson("/api/v1/finance/receivables",
                "keyword", customerName, "size", "10");
        assertThat(page.path("data").path("total").asInt()).isEqualTo(3);
        JsonNode first = page.path("data").path("records").get(0);
        assertThat(first.path("contractTitle").asText()).isEqualTo("财务测试合同");
        assertThat(first.path("customerName").asText()).isEqualTo(customerName);
        assertThat(first.path("amount").decimalValue()).isEqualByComparingTo("300");
        String planId = first.path("id").asText();

        mvc.perform(post("/api/v1/finance/receivables/" + planId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", new BigDecimal("100")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode partial = receivable(planId, customerName);
        assertThat(partial.path("receivedAmount").decimalValue()).isEqualByComparingTo("100");
        assertThat(partial.path("outstandingAmount").decimalValue()).isEqualByComparingTo("200");

        mvc.perform(post("/api/v1/finance/receivables/" + planId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", new BigDecimal("9999")))))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private ResultActions pay(String payableId, BigDecimal amount) throws Exception {
        return mvc.perform(post("/api/v1/finance/payables/" + payableId + "/payments")
                .header(AUTH, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("amount", amount))));
    }

    private JsonNode payable(String payableId, String orderCode) throws Exception {
        JsonNode page = getJson("/api/v1/finance/payables", "keyword", orderCode);
        for (JsonNode record : page.path("data").path("records")) {
            if (payableId.equals(record.path("id").asText())) {
                return record;
            }
        }
        throw new AssertionError("payable not found: " + payableId);
    }

    private JsonNode receivable(String planId, String customerName) throws Exception {
        JsonNode page = getJson("/api/v1/finance/receivables", "keyword", customerName, "size", "10");
        for (JsonNode record : page.path("data").path("records")) {
            if (planId.equals(record.path("id").asText())) {
                return record;
            }
        }
        throw new AssertionError("receivable not found: " + planId);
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
