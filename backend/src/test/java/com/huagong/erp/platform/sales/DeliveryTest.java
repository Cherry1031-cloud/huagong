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
class DeliveryTest {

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
    private String contractItemId;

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
                "name", "出库客户_" + suffix(), "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "出库产品_" + suffix(), "unit", "袋",
                "salePrice", new BigDecimal("100"),
                "purchasePrice", new BigDecimal("60"), "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "DL_" + suffix(), "name", "出库仓_" + suffix(), "status", 1));
        String stockInId = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("10")))));
        mvc.perform(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "出库测试合同_" + suffix(),
                "taxRate", BigDecimal.ZERO,
                "items", List.of(Map.of(
                        "productId", productId,
                        "productName", "出库产品",
                        "unit", "袋",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "costPrice", new BigDecimal("60")))));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        contractItemId = getJson("/api/v1/sales/contracts/" + contractId)
                .path("data").path("items").get(0).path("id").asText();
    }

    @Test
    void deliveryReducesStockAndAccumulatesActualCost() throws Exception {
        String deliveryId = createDelivery(new BigDecimal("4"));
        mvc.perform(post("/api/v1/sales/deliveries/" + deliveryId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode detail = getJson("/api/v1/sales/deliveries/" + deliveryId).path("data");
        assertThat(detail.path("status").asText()).isEqualTo("CONFIRMED");
        assertThat(detail.path("totalCost").decimalValue()).isEqualByComparingTo("240");
        assertThat(stock()).isEqualByComparingTo("6");
        JsonNode contract = getJson("/api/v1/sales/contracts/" + contractId).path("data");
        assertThat(contract.path("deliveredCostAmount").decimalValue()).isEqualByComparingTo("240");
        assertThat(contract.path("actualGrossProfit").decimalValue()).isEqualByComparingTo("760");
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/complete")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/sales/deliveries")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "contractId", contractId,
                                "warehouseId", warehouseId,
                                "items", List.of(Map.of(
                                        "contractItemId", contractItemId,
                                        "quantity", new BigDecimal("7")))))))
                .andExpect(jsonPath("$.code").value("A0409"));

        String second = createDelivery(new BigDecimal("6"));
        mvc.perform(post("/api/v1/sales/deliveries/" + second + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(stock()).isEqualByComparingTo("0");
        JsonNode finished = getJson("/api/v1/sales/contracts/" + contractId).path("data");
        assertThat(finished.path("deliveredCostAmount").decimalValue()).isEqualByComparingTo("600");
        assertThat(finished.path("actualGrossProfit").decimalValue()).isEqualByComparingTo("400");

        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/complete")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String contractCode = finished.path("code").asText();
        JsonNode commission = getJson("/api/v1/performance/commissions?keyword=" + contractCode)
                .path("data").path("records").get(0);
        assertThat(commission.path("grossProfit").decimalValue()).isEqualByComparingTo("400");
        assertThat(commission.path("amount").decimalValue()).isEqualByComparingTo("12");
    }

    private String createDelivery(BigDecimal quantity) throws Exception {
        return postForId("/api/v1/sales/deliveries", Map.of(
                "contractId", contractId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "contractItemId", contractItemId,
                        "quantity", quantity))));
    }

    private BigDecimal stock() throws Exception {
        JsonNode page = getJson("/api/v1/inventory/stocks?productId=" + productId
                + "&warehouseId=" + warehouseId);
        JsonNode records = page.path("data").path("records");
        return records.isEmpty() ? BigDecimal.ZERO : records.get(0).path("quantity").decimalValue();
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

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
