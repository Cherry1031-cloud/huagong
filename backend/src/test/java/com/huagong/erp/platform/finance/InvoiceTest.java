package com.huagong.erp.platform.finance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
class InvoiceTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String customerId;
    private String supplierId;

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
                "name", "发票客户_" + suffix(), "status", 1));
        supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "发票供应商_" + suffix(), "status", 1));
    }

    @Test
    void registersSalesAndPurchaseInvoices() throws Exception {
        String invoiceNo = "INV-" + suffix();
        String invoiceId = postForId("/api/v1/finance/invoices", Map.of(
                "direction", "SALES",
                "invoiceType", "SPECIAL",
                "invoiceNo", invoiceNo,
                "partnerId", customerId,
                "invoiceDate", "2026-11-27",
                "totalAmount", new BigDecimal("106"),
                "taxRate", new BigDecimal("0.06")));
        JsonNode invoice = getJson("/api/v1/finance/invoices/" + invoiceId).path("data");
        assertThat(invoice.path("partnerName").asText()).startsWith("发票客户_");
        assertThat(invoice.path("totalAmount").decimalValue()).isEqualByComparingTo("106");
        assertThat(invoice.path("amountExclTax").decimalValue()).isEqualByComparingTo("100");
        assertThat(invoice.path("taxAmount").decimalValue()).isEqualByComparingTo("6");
        assertThat(invoice.path("status").asText()).isEqualTo("NORMAL");

        mvc.perform(post("/api/v1/finance/invoices")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "direction", "SALES",
                                "invoiceNo", invoiceNo,
                                "partnerId", customerId,
                                "totalAmount", new BigDecimal("100")))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/finance/invoices/" + invoiceId + "/void")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/finance/invoices/" + invoiceId)
                .path("data").path("status").asText()).isEqualTo("VOID");

        String purchaseId = postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE",
                "invoiceType", "NORMAL",
                "invoiceNo", "PINV-" + suffix(),
                "partnerId", supplierId,
                "invoiceDate", "2026-11-27",
                "totalAmount", new BigDecimal("113"),
                "taxRate", new BigDecimal("0.13")));
        JsonNode purchase = getJson("/api/v1/finance/invoices/" + purchaseId).path("data");
        assertThat(purchase.path("amountExclTax").decimalValue()).isEqualByComparingTo("100");
        assertThat(purchase.path("taxAmount").decimalValue()).isEqualByComparingTo("13");
    }

    @Test
    void rejectsInvalidDirection() throws Exception {
        mvc.perform(post("/api/v1/finance/invoices")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "direction", "OTHER",
                                "invoiceNo", "BAD-" + suffix(),
                                "partnerId", customerId,
                                "totalAmount", new BigDecimal("100")))))
                .andExpect(jsonPath("$.code").value("A0400"));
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

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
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
