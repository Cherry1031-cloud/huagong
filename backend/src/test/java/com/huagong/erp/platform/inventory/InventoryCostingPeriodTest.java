package com.huagong.erp.platform.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.finance.period.mapper.FinPeriodMapper;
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
import java.time.LocalDate;
import java.time.YearMonth;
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
class InventoryCostingPeriodTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FinPeriodMapper periodMapper;

    private String token;
    private String productId;
    private String warehouseA;
    private String warehouseB;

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

        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "成本测试品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("10"),
                "salePrice", new BigDecimal("30"), "status", 1));
        warehouseA = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "CA_" + suffix(), "name", "成本仓A", "status", 1));
        warehouseB = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "CB_" + suffix(), "name", "成本仓B", "status", 1));
    }

    @Test
    void calculatesMovingAverageCostThroughInOutTransferAndStocktake() throws Exception {
        stockIn(warehouseA, new BigDecimal("10"), new BigDecimal("10"));
        stockIn(warehouseA, new BigDecimal("10"), new BigDecimal("20"));

        JsonNode stockA = stock(warehouseA);
        assertThat(stockA.path("quantity").decimalValue()).isEqualByComparingTo("20");
        assertThat(stockA.path("avgCost").decimalValue()).isEqualByComparingTo("15");
        assertThat(stockA.path("amount").decimalValue()).isEqualByComparingTo("300");

        String stockOutId = postForId("/api/v1/inventory/stock-outs", Map.of(
                "warehouseId", warehouseA,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("5"),
                        "unitPrice", new BigDecimal("30")))));
        mvc.perform(post("/api/v1/inventory/stock-outs/" + stockOutId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode outTx = latestTransaction(warehouseA);
        assertThat(outTx.path("bizType").asText()).isEqualTo("STOCK_OUT");
        assertThat(outTx.path("unitPrice").decimalValue()).isEqualByComparingTo("30");
        assertThat(outTx.path("unitCost").decimalValue()).isEqualByComparingTo("15");
        assertThat(outTx.path("costAmount").decimalValue()).isEqualByComparingTo("75");
        assertThat(stock(warehouseA).path("quantity").decimalValue()).isEqualByComparingTo("15");

        String transferId = postForId("/api/v1/inventory/transfers", Map.of(
                "fromWarehouseId", warehouseA,
                "toWarehouseId", warehouseB,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("5"),
                        "unitPrice", new BigDecimal("99")))));
        mvc.perform(post("/api/v1/inventory/transfers/" + transferId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode target = stock(warehouseB);
        assertThat(target.path("quantity").decimalValue()).isEqualByComparingTo("5");
        assertThat(target.path("avgCost").decimalValue()).isEqualByComparingTo("15");
        assertThat(target.path("amount").decimalValue()).isEqualByComparingTo("75");
        JsonNode transferIn = latestTransaction(warehouseB);
        assertThat(transferIn.path("bizType").asText()).isEqualTo("STOCK_TRANSFER");
        assertThat(transferIn.path("direction").asText()).isEqualTo("IN");
        assertThat(transferIn.path("unitCost").decimalValue()).isEqualByComparingTo("15");

        String stocktakeId = postForId("/api/v1/inventory/stocktakes", Map.of(
                "warehouseId", warehouseA,
                "items", List.of(Map.of(
                        "productId", productId,
                        "actualQty", new BigDecimal("8")))));
        mvc.perform(post("/api/v1/inventory/stocktakes/" + stocktakeId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode adjusted = stock(warehouseA);
        assertThat(adjusted.path("quantity").decimalValue()).isEqualByComparingTo("8");
        assertThat(adjusted.path("avgCost").decimalValue()).isEqualByComparingTo("15");
        assertThat(adjusted.path("amount").decimalValue()).isEqualByComparingTo("120");
        JsonNode stocktakeTx = latestTransaction(warehouseA);
        assertThat(stocktakeTx.path("bizType").asText()).isEqualTo("STOCKTAKE");
        assertThat(stocktakeTx.path("unitCost").decimalValue()).isEqualByComparingTo("15");
        assertThat(stocktakeTx.path("costAmount").decimalValue()).isEqualByComparingTo("30");

        JsonNode summary = getJson("/api/v1/inventory/stocks/summary", "productId", productId)
                .path("data");
        assertThat(summary.path("totalQuantity").decimalValue()).isEqualByComparingTo("13");
        assertThat(summary.path("totalAmount").decimalValue()).isEqualByComparingTo("195");
    }

    @Test
    void closesAndReopensPeriodAndBlocksStockChanges() throws Exception {
        YearMonth period = YearMonth.now().plusMonths(6);
        String periodText = period.toString();
        String nextPeriod = period.plusMonths(1).toString();
        periodMapper.hardDeleteByPeriod(periodText);
        periodMapper.hardDeleteByPeriod(nextPeriod);

        String draftId = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseA,
                "bizDate", period.atDay(5).toString(),
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("1"),
                        "unitPrice", new BigDecimal("10")))));

        mvc.perform(post("/api/v1/finance/periods/" + periodText + "/close")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/inventory/stock-ins/" + draftId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/finance/periods/" + periodText + "/close")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/inventory/stock-ins")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseA,
                                "bizDate", period.atDay(10).toString(),
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", new BigDecimal("1"),
                                        "unitPrice", new BigDecimal("10")))))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/inventory/stock-ins")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseA,
                                "bizDate", period.plusMonths(1).atDay(5).toString(),
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", new BigDecimal("1"),
                                        "unitPrice", new BigDecimal("10")))))))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/finance/periods/" + periodText + "/reopen")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/inventory/stock-ins")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseA,
                                "bizDate", period.atDay(10).toString(),
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", new BigDecimal("1"),
                                        "unitPrice", new BigDecimal("10")))))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode periods = getJson("/api/v1/finance/periods", "size", "50");
        boolean hasPeriod = false;
        for (JsonNode record : periods.path("data").path("records")) {
            if (periodText.equals(record.path("period").asText())) {
                hasPeriod = true;
                assertThat(record.path("status").asText()).isEqualTo("OPEN");
            }
        }
        assertThat(hasPeriod).isTrue();
    }

    private void stockIn(String warehouseId, BigDecimal quantity, BigDecimal unitPrice) throws Exception {
        String id = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", quantity,
                        "unitPrice", unitPrice))));
        mvc.perform(post("/api/v1/inventory/stock-ins/" + id + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode stock(String warehouseId) throws Exception {
        JsonNode page = getJson("/api/v1/inventory/stocks",
                "productId", productId, "warehouseId", warehouseId);
        return page.path("data").path("records").get(0);
    }

    private JsonNode latestTransaction(String warehouseId) throws Exception {
        return getJson("/api/v1/inventory/transactions",
                "productId", productId, "warehouseId", warehouseId)
                .path("data").path("records").get(0);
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
