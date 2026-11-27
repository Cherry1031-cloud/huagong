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
class EinvoiceTest {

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
                "name", "电票客户_" + suffix(), "status", 1));
        supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "电票供应商_" + suffix(), "status", 1));
    }

    @Test
    void issuesAndVoidsElectronicInvoice() throws Exception {
        String invoiceId = createInvoice("SALES", customerId, "SALES-EI-" + suffix());
        String einvoiceId = postForId("/api/v1/finance/einvoices/issue", Map.of(
                "invoiceId", invoiceId,
                "buyerName", "电票客户",
                "buyerTaxNo", "91310000TEST",
                "sellerName", "华工测试公司",
                "sellerTaxNo", "91310000SELLER"));
        JsonNode detail = getJson("/api/v1/finance/einvoices/" + einvoiceId).path("data");
        assertThat(detail.path("einvoiceNo").asText()).startsWith("EI");
        assertThat(detail.path("status").asText()).isEqualTo("ISSUED");
        assertThat(detail.path("amountExclTax").decimalValue()).isEqualByComparingTo("100");
        assertThat(detail.path("taxAmount").decimalValue()).isEqualByComparingTo("13");
        assertThat(detail.path("totalAmount").decimalValue()).isEqualByComparingTo("113");

        mvc.perform(post("/api/v1/finance/einvoices/issue")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "invoiceId", invoiceId,
                                "buyerName", "电票客户",
                                "sellerName", "华工测试公司"))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/finance/einvoices/" + einvoiceId + "/void")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/finance/einvoices/" + einvoiceId)
                .path("data").path("status").asText()).isEqualTo("VOID");

        postForId("/api/v1/finance/einvoices/issue", Map.of(
                "invoiceId", invoiceId,
                "buyerName", "电票客户",
                "sellerName", "华工测试公司"));
    }

    @Test
    void purchaseInvoiceCannotBeIssuedAsElectronicInvoice() throws Exception {
        String invoiceId = createInvoice("PURCHASE", supplierId, "PURCHASE-EI-" + suffix());
        mvc.perform(post("/api/v1/finance/einvoices/issue")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "invoiceId", invoiceId,
                                "buyerName", "采购方",
                                "sellerName", "供应商"))))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private String createInvoice(String direction, String partnerId, String invoiceNo) throws Exception {
        return postForId("/api/v1/finance/invoices", Map.of(
                "direction", direction,
                "invoiceType", "SPECIAL",
                "invoiceNo", invoiceNo,
                "partnerId", partnerId,
                "invoiceDate", "2026-11-27",
                "totalAmount", new BigDecimal("113"),
                "taxRate", new BigDecimal("0.13")));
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
