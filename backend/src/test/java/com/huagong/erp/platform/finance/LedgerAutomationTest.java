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
class LedgerAutomationTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String customerId;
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
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
        customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "记账客户_" + suffix(), "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "记账产品_" + suffix(), "unit", "袋",
                "salePrice", new BigDecimal("100"),
                "purchasePrice", new BigDecimal("60"), "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "GL_" + suffix(), "name", "记账仓_" + suffix(), "status", 1));
    }

    @Test
    void salesReceiptPostsBankAndReceivableVoucher() throws Exception {
        String contractId = createContract(new BigDecimal("2"));
        JsonNode plans = getJson("/api/v1/sales/contracts/" + contractId + "/payment-plans").path("data");
        String planId = plans.get(0).path("id").asText();
        mvc.perform(post("/api/v1/sales/payment-plans/" + planId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("60")))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode voucher = voucher("SALES_RECEIPT");
        assertThat(entry(voucher, "1002").path("debit").decimalValue()).isEqualByComparingTo("60");
        assertThat(entry(voucher, "1122").path("credit").decimalValue()).isEqualByComparingTo("60");
    }

    @Test
    void expensePaymentPostsManagementExpenseVoucher() throws Exception {
        String expenseId = postForId("/api/v1/finance/expenses", Map.of(
                "title", "记账费用_" + suffix(),
                "items", List.of(Map.of("category", "OTHER", "amount", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/finance/expenses/" + expenseId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/finance/expenses/" + expenseId + "/pay")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode accrual = voucher("EXPENSE_ACCRUAL");
        assertThat(entry(accrual, "6602").path("debit").decimalValue()).isEqualByComparingTo("50");
        assertThat(entry(accrual, "2202").path("credit").decimalValue()).isEqualByComparingTo("50");
        JsonNode voucher = voucher("EXPENSE_PAYMENT");
        assertThat(entry(voucher, "2202").path("debit").decimalValue()).isEqualByComparingTo("50");
        assertThat(entry(voucher, "1002").path("credit").decimalValue()).isEqualByComparingTo("50");
    }

    @Test
    void deliveryPostsCostVoucher() throws Exception {
        stockIn(new BigDecimal("5"));
        String contractId = createContract(new BigDecimal("5"));
        String itemId = getJson("/api/v1/sales/contracts/" + contractId)
                .path("data").path("items").get(0).path("id").asText();
        String deliveryId = postForId("/api/v1/sales/deliveries", Map.of(
                "contractId", contractId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", itemId, "quantity", new BigDecimal("2")))));
        mvc.perform(post("/api/v1/sales/deliveries/" + deliveryId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode voucher = voucher("SALES_DELIVERY");
        assertThat(entry(voucher, "6401").path("debit").decimalValue()).isEqualByComparingTo("120");
        assertThat(entry(voucher, "1405").path("credit").decimalValue()).isEqualByComparingTo("120");
    }

    @Test
    void salesReturnPostsRevenueAndCostReversal() throws Exception {
        stockIn(new BigDecimal("5"));
        String contractId = createContract(new BigDecimal("5"));
        String contractItemId = getJson("/api/v1/sales/contracts/" + contractId)
                .path("data").path("items").get(0).path("id").asText();
        String deliveryId = postForId("/api/v1/sales/deliveries", Map.of(
                "contractId", contractId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "contractItemId", contractItemId,
                        "quantity", new BigDecimal("2")))));
        mvc.perform(post("/api/v1/sales/deliveries/" + deliveryId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String returnId = postForId("/api/v1/sales/returns", Map.of(
                "customerId", customerId,
                "contractId", contractId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("2"),
                        "unitPrice", new BigDecimal("100")))));
        mvc.perform(post("/api/v1/sales/returns/" + returnId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode voucher = voucher("SALES_RETURN");
        assertThat(entry(voucher, "6001").path("debit").decimalValue()).isEqualByComparingTo("200");
        assertThat(entry(voucher, "1122").path("credit").decimalValue()).isEqualByComparingTo("200");
        assertThat(entry(voucher, "1405").path("debit").decimalValue()).isEqualByComparingTo("120");
        assertThat(entry(voucher, "6401").path("credit").decimalValue()).isEqualByComparingTo("120");
    }

    @Test
    void purchasePaymentPostsPayableAndBankVoucher() throws Exception {
        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "记账供应商_" + suffix(), "status", 1));
        String orderId = postForId("/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("2"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId))))
                .andExpect(jsonPath("$.code").value("0000"));
        String orderCode = getJson("/api/v1/purchase/orders/" + orderId).path("data").path("code").asText();
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE", "invoiceType", "NORMAL",
                "invoiceNo", "PINV-" + suffix(), "partnerId", supplierId,
                "purchaseOrderId", orderId, "invoiceDate", "2026-12-10",
                "totalAmount", new BigDecimal("100"), "taxRate", new BigDecimal("0.13")));
        JsonNode payables = getJson("/api/v1/finance/payables", "keyword", orderCode)
                .path("data").path("records");
        String payableId = payables.get(0).path("id").asText();
        mvc.perform(post("/api/v1/finance/payables/" + payableId + "/payments")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("40")))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode voucher = voucher("PURCHASE_PAYMENT");
        assertThat(entry(voucher, "2202").path("debit").decimalValue()).isEqualByComparingTo("40");
        assertThat(entry(voucher, "1002").path("credit").decimalValue()).isEqualByComparingTo("40");
    }

    @Test
    void purchaseReturnPostsPayableAndInventoryVoucher() throws Exception {
        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "退货记账供应商_" + suffix(), "status", 1));
        String orderId = postForId("/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("2"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId))))
                .andExpect(jsonPath("$.code").value("0000"));
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE", "invoiceType", "NORMAL",
                "invoiceNo", "PINV-" + suffix(), "partnerId", supplierId,
                "purchaseOrderId", orderId, "invoiceDate", "2026-12-10",
                "totalAmount", new BigDecimal("100"), "taxRate", new BigDecimal("0.13")));
        String returnId = postForId("/api/v1/purchase/returns", Map.of(
                "supplierId", supplierId,
                "purchaseOrderId", orderId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("1"),
                        "unitPrice", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/purchase/returns/" + returnId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode voucher = voucher("PURCHASE_RETURN");
        assertThat(entry(voucher, "2202").path("debit").decimalValue()).isEqualByComparingTo("50");
        BigDecimal debit = voucher.path("totalDebit").decimalValue();
        BigDecimal credit = voucher.path("totalCredit").decimalValue();
        assertThat(debit).isEqualByComparingTo(credit);
    }

    private String createContract(BigDecimal quantity) throws Exception {
        String contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "记账合同_" + suffix(),
                "taxRate", BigDecimal.ZERO,
                "items", List.of(Map.of(
                        "productId", productId,
                        "productName", "记账产品",
                        "unit", "袋",
                        "quantity", quantity,
                        "unitPrice", new BigDecimal("100"),
                        "costPrice", new BigDecimal("60")))));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        return contractId;
    }

    private void stockIn(BigDecimal quantity) throws Exception {
        String id = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", quantity))));
        mvc.perform(post("/api/v1/inventory/stock-ins/" + id + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode voucher(String sourceType) throws Exception {
        JsonNode records = getJson("/api/v1/finance/vouchers", "sourceType", sourceType, "size", "50")
                .path("data").path("records");
        assertThat(records.size()).isGreaterThan(0);
        String id = records.get(0).path("id").asText();
        return getJson("/api/v1/finance/vouchers/" + id).path("data");
    }

    private JsonNode entry(JsonNode voucher, String code) {
        for (JsonNode entry : voucher.path("entries")) {
            if (code.equals(entry.path("accountCode").asText())) {
                return entry;
            }
        }
        throw new AssertionError("entry not found: " + code);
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
