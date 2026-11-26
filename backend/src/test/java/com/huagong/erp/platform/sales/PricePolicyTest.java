package com.huagong.erp.platform.sales;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.sales.price.entity.SalPricePolicy;
import com.huagong.erp.platform.sales.price.mapper.SalPricePolicyMapper;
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
class PricePolicyTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SalPricePolicyMapper policyMapper;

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
        policyMapper.delete(Wrappers.<SalPricePolicy>lambdaQuery());
        customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "价格客户_" + suffix(), "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "价格产品_" + suffix(), "unit", "袋",
                "salePrice", new BigDecimal("100"),
                "purchasePrice", new BigDecimal("50"), "status", 1));
    }

    @Test
    void customerPolicyWinsOnlyWhenQuantityMatches() throws Exception {
        JsonNode none = match(null, new BigDecimal("1"));
        assertThat(none.path("finalPrice").decimalValue()).isEqualByComparingTo("100");
        assertThat(none.path("policyId").isMissingNode() || none.path("policyId").isNull()).isTrue();

        String global = postForId("/api/v1/sales/price-policies", Map.of(
                "name", "全局九折_" + suffix(),
                "discountRate", new BigDecimal("0.10"),
                "minQuantity", BigDecimal.ZERO,
                "priority", 0));
        assertThat(match(null, new BigDecimal("1")).path("finalPrice").decimalValue())
                .isEqualByComparingTo("90");

        String customerPolicy = postForId("/api/v1/sales/price-policies", Map.of(
                "name", "大客户八折_" + suffix(),
                "customerId", customerId,
                "productId", productId,
                "discountRate", new BigDecimal("0.20"),
                "minQuantity", new BigDecimal("5"),
                "priority", 0));
        assertThat(match(customerId, new BigDecimal("1")).path("finalPrice").decimalValue())
                .isEqualByComparingTo("90");
        JsonNode large = match(customerId, new BigDecimal("5"));
        assertThat(large.path("finalPrice").decimalValue()).isEqualByComparingTo("80");
        assertThat(large.path("policyId").asText()).isEqualTo(customerPolicy);
        assertThat(global).isNotBlank();

        postForId("/api/v1/sales/price-policies", Map.of(
                "name", "过期七折_" + suffix(),
                "customerId", customerId,
                "productId", productId,
                "discountRate", new BigDecimal("0.30"),
                "minQuantity", BigDecimal.ZERO,
                "priority", 100,
                "startDate", "2020-01-01",
                "endDate", "2020-12-31"));
        assertThat(match(customerId, new BigDecimal("5")).path("finalPrice").decimalValue())
                .isEqualByComparingTo("80");
    }

    @Test
    void rejectsInvalidDiscount() throws Exception {
        mvc.perform(post("/api/v1/sales/price-policies")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "非法折扣",
                                "discountRate", new BigDecimal("1.5")))))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private JsonNode match(String customer, BigDecimal quantity) throws Exception {
        var request = get("/api/v1/sales/price-policies/match")
                .header(AUTH, "Bearer " + token)
                .param("productId", productId)
                .param("quantity", quantity.toPlainString());
        if (customer != null) {
            request = request.param("customerId", customer);
        }
        String response = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data");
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

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
