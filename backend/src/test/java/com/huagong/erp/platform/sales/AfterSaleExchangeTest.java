package com.huagong.erp.platform.sales;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
class AfterSaleExchangeTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void exchangeConfirmationCreatesInboundAndOutboundAndIsIdempotent() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String returned = postForId("/api/v1/inventory/products", Map.of(
                "name", "退回品_" + suffix, "unit", "件",
                "purchasePrice", new BigDecimal("10"), "status", 1));
        String replacement = postForId("/api/v1/inventory/products", Map.of(
                "name", "换出品_" + suffix, "unit", "件",
                "purchasePrice", new BigDecimal("20"), "status", 1));
        String returned2 = postForId("/api/v1/inventory/products", Map.of(
                "name", "退回品二_" + suffix, "unit", "件",
                "purchasePrice", new BigDecimal("5"), "status", 1));
        String warehouse = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "AW_" + suffix, "name", "售后仓", "status", 1));

        String stockIn = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouse,
                "items", List.of(Map.of(
                        "productId", replacement,
                        "quantity", new BigDecimal("5")))));
        mvc.perform(post("/api/v1/inventory/stock-ins/" + stockIn + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        String afterSale = postForId("/api/v1/sales/after-sales", Map.of(
                "ticketNo", "AS-" + suffix,
                "type", "EXCHANGE",
                "items", List.of(Map.of(
                        "productId", returned,
                        "quantity", new BigDecimal("2"),
                        "warehouseId", warehouse,
                        "replacementProductId", replacement,
                        "replacementQuantity", BigDecimal.ONE),
                Map.of(
                        "productId", returned2,
                        "quantity", BigDecimal.ONE,
                        "warehouseId", warehouse))));

        mvc.perform(post("/api/v1/sales/after-sales/" + afterSale + "/confirm-exchange")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(stock(returned, warehouse)).isEqualByComparingTo("2");
        assertThat(stock(replacement, warehouse)).isEqualByComparingTo("4");
        assertThat(stock(returned2, warehouse)).isEqualByComparingTo("1");

        JsonNode detail = getJson("/api/v1/sales/after-sales/" + afterSale).path("data");
        assertThat(detail.path("inventoryStatus").asText()).isEqualTo("DONE");
        assertThat(detail.path("items")).hasSize(2);
        java.util.Set<String> inboundIds = new java.util.HashSet<>();
        detail.path("items").forEach(item -> {
            inboundIds.add(item.path("stockInId").asText());
        });
        assertThat(inboundIds).hasSize(2);
        assertThat(detail.path("items").get(0).path("stockOutId").asText()).isNotBlank();

        mvc.perform(post("/api/v1/sales/after-sales/" + afterSale + "/confirm-exchange")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/sales/after-sales")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ticketNo", "AS-REPAIR-" + suffix,
                                "type", "REPAIR",
                                "items", List.of(Map.of(
                                        "productId", returned,
                                        "quantity", BigDecimal.ONE,
                                        "warehouseId", warehouse))))))
                .andExpect(jsonPath("$.code").value("A0400"));

        String repair = postForId("/api/v1/sales/after-sales", Map.of(
                "ticketNo", "AS-REPAIR2-" + suffix,
                "type", "REPAIR"));
        mvc.perform(post("/api/v1/sales/after-sales/" + repair + "/confirm-exchange")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private BigDecimal stock(String productId, String warehouseId) throws Exception {
        JsonNode rows = getJson("/api/v1/inventory/stocks",
                "productId", productId, "warehouseId", warehouseId)
                .path("data").path("records");
        return rows.isEmpty() ? BigDecimal.ZERO
                : rows.get(0).path("quantity").decimalValue();
    }


    @Test
    void computesRepairCostFromLaborAndParts() throws Exception {
        String id = postForId("/api/v1/sales/after-sales", Map.of(
                "ticketNo", "RC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8),
                "type", "REPAIR",
                "status", "OPEN",
                "laborHours", new BigDecimal("2.5"),
                "laborRate", new BigDecimal("100"),
                "partsCost", new BigDecimal("80"),
                "otherCost", new BigDecimal("20")));
        JsonNode view = getJson("/api/v1/sales/after-sales/" + id).path("data");
        assertThat(view.path("repairCost").decimalValue()).isEqualByComparingTo("350");
        assertThat(view.path("laborHours").decimalValue()).isEqualByComparingTo("2.5");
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
        return objectMapper.readTree(mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString());
    }
}
