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
class MultiCurrencyTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String DATE = "2027-09-15";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String customerId;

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
                "name", "外币客户_" + suffix(), "status", 1));
    }

    @Test
    void usdContractAndInvoiceUseBaseCurrencyAmounts() throws Exception {
        String contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "外币合同_" + suffix(),
                "currency", "USD",
                "exchangeRate", new BigDecimal("7.2"),
                "taxRate", BigDecimal.ZERO,
                "items", List.of(Map.of(
                        "productName", "Export Product",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "costPrice", new BigDecimal("60")))));
        postExpect("/api/v1/sales/contracts/" + contractId + "/submit", "0000");
        postExpect("/api/v1/sales/contracts/" + contractId + "/activate", "0000");
        postExpect("/api/v1/sales/contracts/" + contractId + "/complete", "0000");

        JsonNode contract = getJson("/api/v1/sales/contracts/" + contractId).path("data");
        assertThat(contract.path("currency").asText()).isEqualTo("USD");
        assertThat(contract.path("exchangeRate").decimalValue()).isEqualByComparingTo("7.2");
        assertThat(contract.path("totalAmount").decimalValue()).isEqualByComparingTo("1000");
        assertThat(contract.path("baseTotalAmount").decimalValue()).isEqualByComparingTo("7200");
        assertThat(contract.path("baseGrossProfit").decimalValue()).isEqualByComparingTo("2880");

        String contractCode = contract.path("code").asText();
        JsonNode commission = getJson("/api/v1/performance/commissions", "keyword", contractCode)
                .path("data").path("records").get(0);
        assertThat(commission.path("grossProfit").decimalValue()).isEqualByComparingTo("2880");
        assertThat(commission.path("amount").decimalValue()).isEqualByComparingTo("86.4");

        String invoiceId = postForId("/api/v1/finance/invoices", Map.of(
                "direction", "SALES",
                "invoiceType", "SPECIAL",
                "currency", "USD",
                "exchangeRate", new BigDecimal("7.2"),
                "invoiceNo", "USD-INV-" + suffix(),
                "partnerId", customerId,
                "invoiceDate", DATE,
                "totalAmount", new BigDecimal("113"),
                "taxRate", new BigDecimal("0.13")));
        JsonNode invoice = getJson("/api/v1/finance/invoices/" + invoiceId).path("data");
        assertThat(invoice.path("amountExclTax").decimalValue()).isEqualByComparingTo("100");
        assertThat(invoice.path("baseTotalAmount").decimalValue()).isEqualByComparingTo("813.6");
        assertThat(invoice.path("baseAmountExclTax").decimalValue()).isEqualByComparingTo("720");
        assertThat(invoice.path("baseTaxAmount").decimalValue()).isEqualByComparingTo("93.6");

        JsonNode trial = getJson("/api/v1/finance/ledger/trial-balance", "from", DATE, "to", DATE)
                .path("data");
        assertThat(row(trial, "1122").path("debitTotal").decimalValue()).isEqualByComparingTo("813.6");
        assertThat(row(trial, "6001").path("creditTotal").decimalValue()).isEqualByComparingTo("720");
        assertThat(row(trial, "2221").path("creditTotal").decimalValue()).isEqualByComparingTo("93.6");
    }

    @Test
    void baseCurrencyRateIsAlwaysOne() throws Exception {
        JsonNode currencies = getJson("/api/v1/finance/currencies/options").path("data");
        JsonNode cny = null;
        for (JsonNode currency : currencies) {
            if ("CNY".equals(currency.path("code").asText())) {
                cny = currency;
            }
        }
        assertThat(cny).isNotNull();
        assertThat(cny.path("rateToBase").decimalValue()).isEqualByComparingTo("1");
    }

    private JsonNode row(JsonNode trial, String code) {
        for (JsonNode row : trial.path("rows")) {
            if (code.equals(row.path("code").asText())) {
                return row;
            }
        }
        throw new AssertionError("account not found: " + code);
    }

    private void postExpect(String url, String code) throws Exception {
        mvc.perform(post(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code));
    }


    @Test
    void foreignPurchaseInvoiceCreatesPayableAndRecordsFxLoss() throws Exception {
        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "外币供应商_" + suffix(), "status", 1));
        String invoiceNo = "USD-PAY-" + suffix();
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE",
                "invoiceType", "NORMAL",
                "invoiceNo", invoiceNo,
                "partnerId", supplierId,
                "invoiceDate", "2026-12-01",
                "currency", "USD",
                "exchangeRate", new BigDecimal("7"),
                "totalAmount", new BigDecimal("100"),
                "taxRate", BigDecimal.ZERO));

        JsonNode payables = getJson("/api/v1/finance/payables?keyword=" + invoiceNo)
                .path("data");
        assertThat(payables.path("total").asInt()).isEqualTo(1);
        JsonNode payable = payables.path("records").get(0);
        assertThat(payable.path("currency").asText()).isEqualTo("USD");
        assertThat(payable.path("exchangeRate").decimalValue()).isEqualByComparingTo("7");
        assertThat(payable.path("baseTotalAmount").decimalValue()).isEqualByComparingTo("700");

        mvc.perform(post("/api/v1/finance/payables/" + payable.path("id").asText() + "/payments")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("100"),
                                "exchangeRate", new BigDecimal("7.2"),
                                "method", "BANK"))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode paid = getJson("/api/v1/finance/payables?keyword=" + invoiceNo)
                .path("data").path("records").get(0);
        assertThat(paid.path("status").asText()).isEqualTo("PAID");
        assertThat(paid.path("basePaidAmount").decimalValue()).isEqualByComparingTo("720");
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
