package com.huagong.erp.platform.inventory;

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
class InventoryTransferStocktakeTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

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
                "name", "调拨盘点测试品_" + suffix(),
                "unit", "袋",
                "purchasePrice", new BigDecimal("10"),
                "salePrice", new BigDecimal("15"),
                "status", 1));
        warehouseA = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "TA_" + suffix(), "name", "调出仓", "status", 1));
        warehouseB = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "TB_" + suffix(), "name", "调入仓", "status", 1));
    }

    @Test
    void transfersStockBetweenWarehouses() throws Exception {
        stockIn(warehouseA, new BigDecimal("10"));

        String transferId = createTransfer(warehouseA, warehouseB, new BigDecimal("4"));
        JsonNode detail = getJson("/api/v1/inventory/transfers/" + transferId);
        assertThat(detail.path("data").path("code").asText()).startsWith("DB");
        assertThat(detail.path("data").path("status").asText()).isEqualTo("DRAFT");
        assertThat(detail.path("data").path("fromWarehouseName").asText()).isEqualTo("调出仓");

        confirm("/api/v1/inventory/transfers", transferId);

        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("6");
        assertThat(stockQuantity(warehouseB)).isEqualByComparingTo("4");

        JsonNode outTx = getJson("/api/v1/inventory/transactions",
                "productId", productId, "warehouseId", warehouseA);
        JsonNode outbound = outTx.path("data").path("records").get(0);
        assertThat(outbound.path("bizType").asText()).isEqualTo("STOCK_TRANSFER");
        assertThat(outbound.path("direction").asText()).isEqualTo("OUT");

        JsonNode inTx = getJson("/api/v1/inventory/transactions",
                "productId", productId, "warehouseId", warehouseB);
        JsonNode inbound = inTx.path("data").path("records").get(0);
        assertThat(inbound.path("bizType").asText()).isEqualTo("STOCK_TRANSFER");
        assertThat(inbound.path("direction").asText()).isEqualTo("IN");
    }

    @Test
    void rejectsSameWarehouseAndInsufficientStock() throws Exception {
        mvc.perform(post("/api/v1/inventory/transfers")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fromWarehouseId", warehouseA,
                                "toWarehouseId", warehouseA,
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", new BigDecimal("1")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));

        stockIn(warehouseA, new BigDecimal("5"));
        String transferId = createTransfer(warehouseA, warehouseB, new BigDecimal("6"));
        mvc.perform(post("/api/v1/inventory/transfers/" + transferId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("5");
        assertThat(stockQuantity(warehouseB)).isEqualByComparingTo("0");
    }

    @Test
    void stocktakeAdjustsInventoryAndSnapshotsAllStock() throws Exception {
        stockIn(warehouseA, new BigDecimal("10"));

        String snapshotId = postForId("/api/v1/inventory/stocktakes", Map.of(
                "warehouseId", warehouseA));
        JsonNode snapshot = getJson("/api/v1/inventory/stocktakes/" + snapshotId);
        assertThat(snapshot.path("data").path("code").asText()).startsWith("PD");
        assertThat(snapshot.path("data").path("items").size()).isEqualTo(1);
        assertThat(snapshot.path("data").path("items").get(0).path("bookQty").decimalValue())
                .isEqualByComparingTo("10");
        assertThat(snapshot.path("data").path("items").get(0).path("actualQty").decimalValue())
                .isEqualByComparingTo("10");

        String shorter = createStocktake(new BigDecimal("7"));
        confirm("/api/v1/inventory/stocktakes", shorter);
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("7");

        JsonNode tx = getJson("/api/v1/inventory/transactions",
                "productId", productId, "warehouseId", warehouseA);
        JsonNode adjustment = tx.path("data").path("records").get(0);
        assertThat(adjustment.path("bizType").asText()).isEqualTo("STOCKTAKE");
        assertThat(adjustment.path("direction").asText()).isEqualTo("OUT");
        assertThat(adjustment.path("quantity").decimalValue()).isEqualByComparingTo("3");
        assertThat(adjustment.path("beforeQty").decimalValue()).isEqualByComparingTo("10");
        assertThat(adjustment.path("afterQty").decimalValue()).isEqualByComparingTo("7");

        String longer = createStocktake(new BigDecimal("9"));
        confirm("/api/v1/inventory/stocktakes", longer);
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("9");

        JsonNode gains = getJson("/api/v1/inventory/transactions",
                "productId", productId, "warehouseId", warehouseA);
        JsonNode gain = gains.path("data").path("records").get(0);
        assertThat(gain.path("direction").asText()).isEqualTo("IN");
        assertThat(gain.path("quantity").decimalValue()).isEqualByComparingTo("2");
    }

    @Test
    void transfersAndStocktakesSerialNumbers() throws Exception {
        String s1 = "TR-S1-" + suffix();
        String s2 = "TR-S2-" + suffix();
        String s3 = "TR-S3-" + suffix();
        String stockInId = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseA,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("3"),
                        "serialNos", List.of(s1, s2, s3)))));
        confirm("/api/v1/inventory/stock-ins", stockInId);

        String transferId = postForId("/api/v1/inventory/transfers", Map.of(
                "fromWarehouseId", warehouseA,
                "toWarehouseId", warehouseB,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("2"),
                        "serialNos", List.of(s1, s2)))));
        confirm("/api/v1/inventory/transfers", transferId);
        JsonNode moved = getJson("/api/v1/inventory/trace/serial", "serialNo", s1).path("data");
        assertThat(moved.path("warehouseCode").asText()).startsWith("TB_");

        String stocktakeId = postForId("/api/v1/inventory/stocktakes", Map.of(
                "warehouseId", warehouseB,
                "items", List.of(Map.of(
                        "productId", productId,
                        "actualQty", new BigDecimal("1"),
                        "serialNos", List.of(s1)))));
        confirm("/api/v1/inventory/stocktakes", stocktakeId);
        JsonNode loss = getJson("/api/v1/inventory/trace/serial", "serialNo", s2).path("data");
        assertThat(loss.path("status").asText()).isEqualTo("OUTBOUND");

        String gainSerial = "TR-S4-" + suffix();
        String gainDoc = postForId("/api/v1/inventory/stocktakes", Map.of(
                "warehouseId", warehouseB,
                "items", List.of(Map.of(
                        "productId", productId,
                        "actualQty", new BigDecimal("2"),
                        "serialNos", List.of(s1, gainSerial)))));
        confirm("/api/v1/inventory/stocktakes", gainDoc);
        JsonNode gain = getJson("/api/v1/inventory/trace/serial", "serialNo", gainSerial).path("data");
        assertThat(gain.path("status").asText()).isEqualTo("IN_STOCK");
    }

    @Test
    void stocktakeRejectsStaleBookQuantity() throws Exception {
        stockIn(warehouseA, new BigDecimal("10"));
        String stocktakeId = createStocktake(new BigDecimal("5"));

        String stockOutId = postForId("/api/v1/inventory/stock-outs", Map.of(
                "warehouseId", warehouseA,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("2")))));
        confirm("/api/v1/inventory/stock-outs", stockOutId);
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("8");

        mvc.perform(post("/api/v1/inventory/stocktakes/" + stocktakeId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("8");
    }

    private void stockIn(String warehouseId, BigDecimal quantity) throws Exception {
        String id = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", quantity))));
        confirm("/api/v1/inventory/stock-ins", id);
    }

    private String createTransfer(String fromId, String toId, BigDecimal quantity) throws Exception {
        return postForId("/api/v1/inventory/transfers", Map.of(
                "fromWarehouseId", fromId,
                "toWarehouseId", toId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", quantity))));
    }

    private String createStocktake(BigDecimal actualQty) throws Exception {
        return postForId("/api/v1/inventory/stocktakes", Map.of(
                "warehouseId", warehouseA,
                "items", List.of(Map.of(
                        "productId", productId,
                        "actualQty", actualQty))));
    }

    private void confirm(String base, String id) throws Exception {
        mvc.perform(post(base + "/" + id + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private BigDecimal stockQuantity(String warehouseId) throws Exception {
        JsonNode page = getJson("/api/v1/inventory/stocks",
                "productId", productId, "warehouseId", warehouseId);
        JsonNode records = page.path("data").path("records");
        if (records.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return records.get(0).path("quantity").decimalValue();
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
