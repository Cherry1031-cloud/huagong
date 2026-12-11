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
class SalesReturnTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String customerId;
    private String productId;
    private String warehouseId;
    private String contractId;
    private String contractCode;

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
                "name", "退货客户_" + suffix(), "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "退货商品_" + suffix(), "unit", "袋",
                "salePrice", new BigDecimal("100"),
                "purchasePrice", new BigDecimal("60"), "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "SR_" + suffix(), "name", "销售退货仓_" + suffix(), "status", 1));
        contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "退货测试合同_" + suffix(),
                "items", List.of(Map.of(
                        "productId", productId,
                        "productName", "退货商品",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "costPrice", new BigDecimal("60")))));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        contractCode = getJson("/api/v1/sales/contracts/" + contractId).path("data").path("code").asText();

        String stockInId = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId,
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("60")))));
        mvc.perform(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String itemId = getJson("/api/v1/sales/contracts/" + contractId)
                .path("data").path("items").get(0).path("id").asText();
        String deliveryId = postForId("/api/v1/sales/deliveries", Map.of(
                "contractId", contractId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", itemId,
                        "quantity", new BigDecimal("10")))));
        mvc.perform(post("/api/v1/sales/deliveries/" + deliveryId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void returnIncreasesStockAndReducesReceivable() throws Exception {
        String returnId = postForId("/api/v1/sales/returns", returnBody(contractId,
                new BigDecimal("2"), new BigDecimal("100")));
        JsonNode detail = getJson("/api/v1/sales/returns/" + returnId).path("data");
        assertThat(detail.path("code").asText()).startsWith("XT");
        assertThat(detail.path("status").asText()).isEqualTo("DRAFT");
        assertThat(detail.path("contractCode").asText()).isEqualTo(contractCode);
        assertThat(detail.path("customerName").asText()).startsWith("退货客户_");

        mvc.perform(post("/api/v1/sales/returns/" + returnId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(stock()).isEqualByComparingTo("2");
        assertThat(planTotal()).isEqualByComparingTo("800");

        JsonNode credit = getJson("/api/v1/crm/customers/" + customerId + "/credit").path("data");
        assertThat(credit.path("usedAmount").decimalValue()).isEqualByComparingTo("800");

        JsonNode returnable = getJson("/api/v1/sales/returns/returnable/" + contractId).path("data");
        assertThat(returnable.get(0).path("returnedQuantity").decimalValue()).isEqualByComparingTo("2");
        assertThat(returnable.get(0).path("returnableQuantity").decimalValue()).isEqualByComparingTo("8");

        String tooMany = postForId("/api/v1/sales/returns", returnBody(contractId,
                new BigDecimal("9"), new BigDecimal("100")));
        mvc.perform(post("/api/v1/sales/returns/" + tooMany + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stock()).isEqualByComparingTo("2");

        String tooExpensive = postForId("/api/v1/sales/returns", returnBody(contractId,
                new BigDecimal("1"), new BigDecimal("2000")));
        mvc.perform(post("/api/v1/sales/returns/" + tooExpensive + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stock()).isEqualByComparingTo("2");
    }

    @Test
    void returnWithoutContractOnlyMovesStock() throws Exception {
        String returnId = postForId("/api/v1/sales/returns", returnBody(null,
                new BigDecimal("1"), new BigDecimal("100")));
        mvc.perform(post("/api/v1/sales/returns/" + returnId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(stock()).isEqualByComparingTo("1");
        assertThat(planTotal()).isEqualByComparingTo("1000");
    }

    private Map<String, Object> returnBody(String contract, BigDecimal quantity, BigDecimal unitPrice) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("customerId", customerId);
        if (contract != null) {
            body.put("contractId", contract);
        }
        body.put("warehouseId", warehouseId);
        body.put("reason", "客户退换货");
        body.put("items", List.of(Map.of(
                "productId", productId,
                "quantity", quantity,
                "unitPrice", unitPrice)));
        return body;
    }

    private BigDecimal stock() throws Exception {
        JsonNode page = getJson("/api/v1/inventory/stocks?productId=" + productId
                + "&warehouseId=" + warehouseId);
        JsonNode records = page.path("data").path("records");
        return records.isEmpty() ? BigDecimal.ZERO : records.get(0).path("quantity").decimalValue();
    }

    private BigDecimal planTotal() throws Exception {
        JsonNode plans = getJson("/api/v1/sales/contracts/" + contractId + "/payment-plans").path("data");
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode plan : plans) {
            total = total.add(plan.path("amount").decimalValue());
        }
        return total;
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
