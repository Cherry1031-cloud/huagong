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
class StatementTest {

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
    void buildsCustomerAndSupplierStatements() throws Exception {
        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "对账客户_" + suffix(), "type", "COMPANY", "status", 1));
        String contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "对账合同_" + suffix(),
                "type", "PRODUCT",
                "taxRate", 0,
                "items", List.of(Map.of(
                        "productName", "服务A",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "taxRate", 0,
                        "costPrice", new BigDecimal("60")))));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode plan = getJson("/api/v1/sales/contracts/" + contractId + "/payment-plans")
                .path("data").get(0);
        mvc.perform(post("/api/v1/finance/receivables/" + plan.path("id").asText() + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", new BigDecimal("100")))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode customerStatement = getJson("/api/v1/finance/statements/customers/" + customerId)
                .path("data");
        assertThat(customerStatement.path("customerName").asText()).startsWith("对账客户_");
        assertThat(customerStatement.path("totalAmount").decimalValue()).isEqualByComparingTo("1000");
        assertThat(customerStatement.path("totalReceived").decimalValue()).isEqualByComparingTo("100");
        assertThat(customerStatement.path("totalOutstanding").decimalValue()).isEqualByComparingTo("900");
        assertThat(customerStatement.path("lines").size()).isEqualTo(3);

        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "对账供应商_" + suffix(), "status", 1));
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "对账产品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("50"), "status", 1));
        String warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "ST_" + suffix(), "name", "对账仓_" + suffix(), "status", 1));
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
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE", "invoiceType", "NORMAL",
                "invoiceNo", "PINV-" + suffix(), "partnerId", supplierId,
                "purchaseOrderId", orderId, "invoiceDate", "2026-12-10",
                "totalAmount", new BigDecimal("200"), "taxRate", new BigDecimal("0.13")));
        JsonNode payable = getJson("/api/v1/finance/payables", "keyword", orderCode)
                .path("data").path("records").get(0);
        mvc.perform(post("/api/v1/finance/payables/" + payable.path("id").asText() + "/payments")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", new BigDecimal("50")))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode supplierStatement = getJson("/api/v1/finance/statements/suppliers/" + supplierId)
                .path("data");
        assertThat(supplierStatement.path("supplierName").asText()).startsWith("对账供应商_");
        assertThat(supplierStatement.path("totalAmount").decimalValue()).isEqualByComparingTo("200");
        assertThat(supplierStatement.path("totalPaid").decimalValue()).isEqualByComparingTo("50");
        assertThat(supplierStatement.path("totalOutstanding").decimalValue()).isEqualByComparingTo("150");
        assertThat(supplierStatement.path("lines").size()).isEqualTo(1);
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
