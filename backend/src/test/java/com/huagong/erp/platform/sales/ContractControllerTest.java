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
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ContractControllerTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;
    private String customerId;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin", "Admin@123");
        customerId = createCustomer("合同客户_" + suffix());
    }

    @Test
    void calculatesAmountsAndMovesStatus() throws Exception {
        String contractId = createContract("测试合同", "1120");
        JsonNode detail = getJson("/api/v1/sales/contracts/" + contractId).path("data");

        assertThat(detail.path("code").asText()).startsWith("HT");
        assertThat(detail.path("status").asText()).isEqualTo("DRAFT");
        assertThat(detail.path("totalAmount").decimalValue()).isEqualByComparingTo(new BigDecimal("1120.0000"));
        assertThat(detail.path("amountExclTax").decimalValue()).isEqualByComparingTo(new BigDecimal("991.1504"));
        assertThat(detail.path("taxAmount").decimalValue()).isEqualByComparingTo(new BigDecimal("128.8496"));
        assertThat(detail.path("costAmount").decimalValue()).isEqualByComparingTo(new BigDecimal("750.0000"));
        assertThat(detail.path("grossProfit").decimalValue()).isEqualByComparingTo(new BigDecimal("241.1504"));

        JsonNode items = detail.path("items");
        assertThat(items.size()).isEqualTo(2);
        assertThat(items.get(0).path("amountInclTax").decimalValue()).isEqualByComparingTo(new BigDecimal("900.0000"));
        assertThat(items.get(1).path("amountInclTax").decimalValue()).isEqualByComparingTo(new BigDecimal("250.0000"));

        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/sales/contracts/" + contractId).path("data").path("status").asText())
                .isEqualTo("PENDING");

        mvc.perform(put("/api/v1/sales/contracts/" + contractId)
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(contractBody("修改合同"))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/complete")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/sales/contracts/" + contractId).path("data").path("status").asText())
                .isEqualTo("COMPLETED");

        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/close")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/sales/contracts/" + contractId).path("data").path("status").asText())
                .isEqualTo("CLOSED");
    }

    @Test
    void generatesPaymentPlansOnActivationAndReceives() throws Exception {
        String contractId = createContract("收款计划合同", "1120");
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode plans = getJson("/api/v1/sales/contracts/" + contractId + "/payment-plans").path("data");
        assertThat(plans.size()).isEqualTo(3);
        assertThat(plans.get(0).path("amount").decimalValue()).isEqualByComparingTo(new BigDecimal("336.0000"));
        assertThat(plans.get(1).path("amount").decimalValue()).isEqualByComparingTo(new BigDecimal("672.0000"));
        assertThat(plans.get(2).path("amount").decimalValue()).isEqualByComparingTo(new BigDecimal("112.0000"));
        assertThat(plans.get(0).path("status").asText()).isEqualTo("PENDING");

        String planId = plans.get(0).path("id").asText();
        mvc.perform(post("/api/v1/sales/payment-plans/" + planId + "/receive")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", new BigDecimal("100")))))
                .andExpect(jsonPath("$.code").value("0000"));

        plans = getJson("/api/v1/sales/contracts/" + contractId + "/payment-plans").path("data");
        assertThat(plans.get(0).path("status").asText()).isEqualTo("PARTIAL");
        assertThat(plans.get(0).path("receivedAmount").decimalValue()).isEqualByComparingTo(new BigDecimal("100.0000"));

        mvc.perform(post("/api/v1/sales/payment-plans/" + planId + "/receive")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", new BigDecimal("236")))))
                .andExpect(jsonPath("$.code").value("0000"));

        plans = getJson("/api/v1/sales/contracts/" + contractId + "/payment-plans").path("data");
        assertThat(plans.get(0).path("status").asText()).isEqualTo("PAID");
    }

    @Test
    void reopensCompletedOrClosedContract() throws Exception {
        String contractId = createContract("误关闭合同", "1120");
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/complete")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/close")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/reopen")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/sales/contracts/" + contractId).path("data").path("status").asText())
                .isEqualTo("ACTIVE");

        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/reopen")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    @Test
    void exportsContractsToExcel() throws Exception {
        mvc.perform(get("/api/v1/sales/contracts/export")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("spreadsheetml")));
    }

    @Test
    void deletesDraftContract() throws Exception {
        String contractId = createContract("待删除合同", "1120");

        mvc.perform(delete("/api/v1/sales/contracts/" + contractId)
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode page = contractPage("待删除合同");
        assertThat(page.path("total").asInt()).isZero();
    }

    private String createContract(String title, String expectedTotal) throws Exception {
        String response = mvc.perform(post("/api/v1/sales/contracts")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(contractBody(title))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private JsonNode contractPage(String keyword) throws Exception {
        String response = mvc.perform(get("/api/v1/sales/contracts")
                        .header(AUTH, "Bearer " + adminToken)
                        .param("keyword", keyword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private Map<String, Object> contractBody(String title) {
        return Map.ofEntries(
                Map.entry("customerId", customerId),
                Map.entry("title", title),
                Map.entry("type", "PRODUCT"),
                Map.entry("taxRate", new BigDecimal("0.13")),
                Map.entry("discountAmount", new BigDecimal("50")),
                Map.entry("freightAmount", new BigDecimal("20")),
                Map.entry("items", List.of(
                        Map.ofEntries(
                                Map.entry("productName", "产品A"),
                                Map.entry("quantity", new BigDecimal("10")),
                                Map.entry("unitPrice", new BigDecimal("100")),
                                Map.entry("taxRate", new BigDecimal("0.13")),
                                Map.entry("discountRate", new BigDecimal("0.1")),
                                Map.entry("costPrice", new BigDecimal("60"))),
                        Map.ofEntries(
                                Map.entry("productName", "产品B"),
                                Map.entry("quantity", new BigDecimal("5")),
                                Map.entry("unitPrice", new BigDecimal("50")),
                                Map.entry("taxRate", new BigDecimal("0.13")),
                                Map.entry("costPrice", new BigDecimal("30"))))));
    }

    private String createCustomer(String name) throws Exception {
        String response = mvc.perform(post("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name, "type", "COMPANY", "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + adminToken))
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
