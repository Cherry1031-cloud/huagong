package com.huagong.erp.platform.sales;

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
class CustomerCreditTest {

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
                "name", "信用客户_" + suffix(),
                "creditLimit", new BigDecimal("1000"),
                "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "信用产品_" + suffix(), "unit", "袋",
                "salePrice", new BigDecimal("100"),
                "purchasePrice", new BigDecimal("60"), "status", 1));
    }

    @Test
    void blocksContractActivationWhenCreditExceeded() throws Exception {
        String first = contract(new BigDecimal("8"));
        submit(first);
        activate(first, "0000");

        JsonNode credit = getJson("/api/v1/crm/customers/" + customerId + "/credit").path("data");
        assertThat(credit.path("creditLimit").decimalValue()).isEqualByComparingTo("1000");
        assertThat(credit.path("usedAmount").decimalValue()).isEqualByComparingTo("800");
        assertThat(credit.path("availableAmount").decimalValue()).isEqualByComparingTo("200");

        String second = contract(new BigDecimal("3"));
        submit(second);
        activate(second, "A0409");

        JsonNode plans = getJson("/api/v1/sales/contracts/" + first + "/payment-plans").path("data");
        String planId = plans.get(0).path("id").asText();
        mvc.perform(post("/api/v1/sales/payment-plans/" + planId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("240"), "remark", "回款"))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode after = getJson("/api/v1/crm/customers/" + customerId + "/credit").path("data");
        assertThat(after.path("usedAmount").decimalValue()).isEqualByComparingTo("560");
        assertThat(after.path("availableAmount").decimalValue()).isEqualByComparingTo("440");
        activate(second, "0000");
    }

    @Test
    void unlimitedCreditIsNotBlocked() throws Exception {
        String freeCustomer = postForId("/api/v1/crm/customers", Map.of(
                "name", "不限额客户_" + suffix(), "creditLimit", BigDecimal.ZERO, "status", 1));
        String contractId = contractFor(freeCustomer, new BigDecimal("50"));
        submit(contractId);
        activate(contractId, "0000");
        JsonNode credit = getJson("/api/v1/crm/customers/" + freeCustomer + "/credit").path("data");
        JsonNode available = credit.path("availableAmount");
        assertThat(available.isNull() || available.isMissingNode()).isTrue();
    }

    private String contract(BigDecimal quantity) throws Exception {
        return contractFor(customerId, quantity);
    }

    private String contractFor(String customer, BigDecimal quantity) throws Exception {
        return postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customer,
                "title", "信用测试合同_" + suffix(),
                "items", List.of(Map.of(
                        "productId", productId,
                        "productName", "信用产品",
                        "quantity", quantity,
                        "unitPrice", new BigDecimal("100"),
                        "costPrice", new BigDecimal("60")))));
    }

    private void submit(String id) throws Exception {
        mvc.perform(post("/api/v1/sales/contracts/" + id + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private void activate(String id, String expectedCode) throws Exception {
        mvc.perform(post("/api/v1/sales/contracts/" + id + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value(expectedCode));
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
