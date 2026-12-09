package com.huagong.erp.platform.sales;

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
class QuotationTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String customerId;
    private String productId;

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
                "name", "报价客户_" + suffix(), "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "报价产品_" + suffix(), "unit", "袋",
                "salePrice", new BigDecimal("100"),
                "purchasePrice", new BigDecimal("50"), "status", 1));
    }

    @Test
    void convertsAcceptedQuotationToContract() throws Exception {
        String quotationId = createQuotation();
        JsonNode detail = getJson("/api/v1/sales/quotations/" + quotationId).path("data");
        assertThat(detail.path("code").asText()).startsWith("BJ");
        assertThat(detail.path("status").asText()).isEqualTo("DRAFT");
        assertThat(detail.path("totalAmount").decimalValue()).isEqualByComparingTo("1000");

        postExpect("/api/v1/sales/quotations/" + quotationId + "/convert", "A0409");

        postExpect("/api/v1/sales/quotations/" + quotationId + "/send", "0000");
        postExpect("/api/v1/sales/quotations/" + quotationId + "/accept", "0000");
        String contractId = postForId("/api/v1/sales/quotations/" + quotationId + "/convert");

        JsonNode converted = getJson("/api/v1/sales/quotations/" + quotationId).path("data");
        assertThat(converted.path("status").asText()).isEqualTo("CONVERTED");
        assertThat(converted.path("contractId").asText()).isEqualTo(contractId);
        assertThat(converted.path("contractCode").asText()).startsWith("HT");

        JsonNode contract = getJson("/api/v1/sales/contracts/" + contractId).path("data");
        assertThat(contract.path("status").asText()).isEqualTo("DRAFT");
        assertThat(contract.path("totalAmount").decimalValue()).isEqualByComparingTo("1000");
        assertThat(contract.path("items").get(0).path("productId").asText()).isEqualTo(productId);

        JsonNode changes = getJson("/api/v1/sales/contracts/" + contractId + "/changes").path("data");
        assertThat(changes.size()).isEqualTo(1);
        assertThat(changes.get(0).path("changeType").asText()).isEqualTo("FROM_QUOTATION");
        assertThat(changes.get(0).path("sourceId").asText()).isEqualTo(quotationId);
    }

    @Test
    void submitsQuotationForApproval() throws Exception {
        String quotationId = createQuotation();
        postExpect("/api/v1/sales/quotations/" + quotationId + "/submit", "0000");
        JsonNode submitted = getJson("/api/v1/sales/quotations/" + quotationId).path("data");
        // No QUOTATION flow is configured in the test tenant, so approval is skipped.
        assertThat(submitted.path("status").asText()).isEqualTo("SENT");
        postExpect("/api/v1/sales/quotations/" + quotationId + "/submit", "A0409");
    }

    @Test
    void rejectsSentQuotation() throws Exception {
        String quotationId = createQuotation();
        postExpect("/api/v1/sales/quotations/" + quotationId + "/send", "0000");
        postExpect("/api/v1/sales/quotations/" + quotationId + "/reject", "0000");
        assertThat(getJson("/api/v1/sales/quotations/" + quotationId)
                .path("data").path("status").asText()).isEqualTo("REJECTED");
        postExpect("/api/v1/sales/quotations/" + quotationId + "/accept", "A0409");
    }

    private String createQuotation() throws Exception {
        return postForId("/api/v1/sales/quotations", Map.of(
                "customerId", customerId,
                "title", "报价测试_" + suffix(),
                "validUntil", "2026-12-31",
                "taxRate", BigDecimal.ZERO,
                "items", List.of(Map.of(
                        "productId", productId,
                        "productName", "报价产品",
                        "unit", "袋",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "costPrice", new BigDecimal("50")))));
    }

    private void postExpect(String url, String code) throws Exception {
        mvc.perform(post(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code));
    }

    private String postForId(String url) throws Exception {
        String response = mvc.perform(post(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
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
