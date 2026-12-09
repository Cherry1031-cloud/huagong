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
import java.time.LocalDate;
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
class InventoryBatchTest {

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
                "name", "批次测试品_" + suffix(),
                "unit", "袋",
                "purchasePrice", new BigDecimal("10"),
                "salePrice", new BigDecimal("15"),
                "status", 1));
        warehouseA = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "BA_" + suffix(), "name", "批次仓A", "status", 1));
        warehouseB = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "BB_" + suffix(), "name", "批次仓B", "status", 1));
    }

    @Test
    void requiresBatchForOutboundAndTracksBatchQuantity() throws Exception {
        stockIn(warehouseA, "B1", LocalDate.now().plusDays(10), new BigDecimal("10"));

        JsonNode batches = getJson("/api/v1/inventory/batches",
                "productId", productId, "warehouseId", warehouseA);
        assertThat(batches.path("data").path("total").asInt()).isEqualTo(1);
        JsonNode batch = batches.path("data").path("records").get(0);
        assertThat(batch.path("batchNo").asText()).isEqualTo("B1");
        assertThat(batch.path("quantity").decimalValue()).isEqualByComparingTo("10");
        assertThat(batch.path("unitCost").decimalValue()).isEqualByComparingTo("10");
        assertThat(batch.path("amount").decimalValue()).isEqualByComparingTo("100");
        assertThat(batch.path("status").asText()).isEqualTo("EXPIRING");

        String noBatchOut = postForId("/api/v1/inventory/stock-outs", Map.of(
                "warehouseId", warehouseA,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("3")))));
        mvc.perform(post("/api/v1/inventory/stock-outs/" + noBatchOut + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("10");

        String batchOut = postForId("/api/v1/inventory/stock-outs", Map.of(
                "warehouseId", warehouseA,
                "items", List.of(Map.of(
                        "productId", productId,
                        "batchNo", "B1",
                        "quantity", new BigDecimal("3")))));
        confirm("/api/v1/inventory/stock-outs", batchOut);
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("7");
        assertThat(batchQuantity(warehouseA, "B1")).isEqualByComparingTo("7");

        JsonNode tx = getJson("/api/v1/inventory/transactions",
                "productId", productId, "warehouseId", warehouseA);
        JsonNode latest = tx.path("data").path("records").get(0);
        assertThat(latest.path("batchNo").asText()).isEqualTo("B1");
        assertThat(latest.path("expiryDate").asText()).isEqualTo(LocalDate.now().plusDays(10).toString());

        JsonNode trace = getJson("/api/v1/inventory/trace/batch",
                "batchNo", "B1", "productId", productId, "warehouseId", warehouseA);
        assertThat(trace.path("code").asText()).isEqualTo("0000");
        assertThat(trace.path("data").path("batches")).hasSize(1);
        assertThat(trace.path("data").path("batches").get(0).path("quantity").decimalValue())
                .isEqualByComparingTo("7");
        assertThat(trace.path("data").path("events")).hasSize(2);
        assertThat(trace.path("data").path("events").get(0).path("direction").asText())
                .isEqualTo("IN");
        assertThat(trace.path("data").path("events").get(1).path("direction").asText())
                .isEqualTo("OUT");
    }

    @Test
    void batchLinksTrackFinishedGoodsAndCustomer() throws Exception {
        stockIn(warehouseA, "L1", LocalDate.now().plusDays(30), new BigDecimal("10"));
        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "批次客户_" + suffix(), "status", 1));
        String stockOut = postForId("/api/v1/inventory/stock-outs", Map.of(
                "warehouseId", warehouseA,
                "customerId", customerId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "batchNo", "L1",
                        "quantity", new BigDecimal("2")))));
        confirm("/api/v1/inventory/stock-outs", stockOut);

        String finishedId = postForId("/api/v1/inventory/products", Map.of(
                "name", "成品_" + suffix(),
                "unit", "件",
                "purchasePrice", new BigDecimal("20"),
                "salePrice", new BigDecimal("30"),
                "status", 1));
        postForId("/api/v1/inventory/trace/batch/link", Map.of(
                "sourceProductId", productId,
                "sourceBatchNo", "L1",
                "targetProductId", finishedId,
                "targetBatchNo", "FG-" + suffix(),
                "quantity", new BigDecimal("2"),
                "remark", "完工入库"));

        JsonNode trace = getJson("/api/v1/inventory/trace/batch",
                "batchNo", "L1", "productId", productId, "warehouseId", warehouseA).path("data");
        assertThat(trace.path("links")).hasSize(1);
        assertThat(trace.path("links").get(0).path("targetBatchNo").asText()).startsWith("FG-");
        assertThat(trace.path("events").get(1).path("party").asText()).startsWith("批次客户_");
    }

    @Test
    void filtersBatchesByExpiryStatus() throws Exception {
        stockIn(warehouseA, "EXPIRED", LocalDate.now().minusDays(1), new BigDecimal("1"));
        stockIn(warehouseA, "SOON", LocalDate.now().plusDays(10), new BigDecimal("2"));
        stockIn(warehouseA, "LATER", LocalDate.now().plusDays(100), new BigDecimal("3"));

        assertThat(batchPage("EXPIRED").path("data").path("total").asInt()).isEqualTo(1);
        assertThat(batchPage("EXPIRING").path("data").path("total").asInt()).isEqualTo(1);
        assertThat(batchPage("NORMAL").path("data").path("total").asInt()).isEqualTo(1);

        JsonNode all = getJson("/api/v1/inventory/batches",
                "productId", productId, "warehouseId", warehouseA, "size", "10");
        assertThat(all.path("data").path("total").asInt()).isEqualTo(3);
        assertThat(all.path("data").path("records").get(0).path("batchNo").asText()).isEqualTo("EXPIRED");
    }

    @Test
    void transfersBatchesAndReconcilesStocktake() throws Exception {
        stockIn(warehouseA, "T1", LocalDate.now().plusDays(30), new BigDecimal("10"));

        String noBatch = createTransfer(new BigDecimal("2"), null);
        mvc.perform(post("/api/v1/inventory/transfers/" + noBatch + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));

        String withBatch = createTransfer(new BigDecimal("2"), "T1");
        confirm("/api/v1/inventory/transfers", withBatch);
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("8");
        assertThat(stockQuantity(warehouseB)).isEqualByComparingTo("2");
        assertThat(batchQuantity(warehouseB, "T1")).isEqualByComparingTo("2");

        String shrink = createStocktake(new BigDecimal("6"));
        confirm("/api/v1/inventory/stocktakes", shrink);
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("6");
        assertThat(batchQuantity(warehouseA, "T1")).isEqualByComparingTo("6");

        String grow = createStocktake(new BigDecimal("7"));
        confirm("/api/v1/inventory/stocktakes", grow);
        assertThat(stockQuantity(warehouseA)).isEqualByComparingTo("7");
        assertThat(batchTotal(warehouseA)).isEqualByComparingTo("7");
        assertThat(batchQuantity(warehouseA, "盘点调整")).isEqualByComparingTo("1");
    }

    private void stockIn(String warehouseId, String batchNo, LocalDate expiryDate, BigDecimal quantity)
            throws Exception {
        String id = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "batchNo", batchNo,
                        "expiryDate", expiryDate.toString(),
                        "quantity", quantity))));
        confirm("/api/v1/inventory/stock-ins", id);
    }

    private String createTransfer(BigDecimal quantity, String batchNo) throws Exception {
        Map<String, Object> item = new java.util.HashMap<>();
        item.put("productId", productId);
        item.put("quantity", quantity);
        if (batchNo != null) {
            item.put("batchNo", batchNo);
        }
        return postForId("/api/v1/inventory/transfers", Map.of(
                "fromWarehouseId", warehouseA,
                "toWarehouseId", warehouseB,
                "items", List.of(item)));
    }

    private String createStocktake(BigDecimal actualQty) throws Exception {
        return postForId("/api/v1/inventory/stocktakes", Map.of(
                "warehouseId", warehouseA,
                "items", List.of(Map.of(
                        "productId", productId,
                        "actualQty", actualQty))));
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

    private BigDecimal batchQuantity(String warehouseId, String batchNo) throws Exception {
        JsonNode page = getJson("/api/v1/inventory/batches",
                "productId", productId, "warehouseId", warehouseId, "size", "50");
        for (JsonNode record : page.path("data").path("records")) {
            if (batchNo.equals(record.path("batchNo").asText())) {
                return record.path("quantity").decimalValue();
            }
        }
        return BigDecimal.ZERO;
    }

    private BigDecimal batchTotal(String warehouseId) throws Exception {
        JsonNode page = getJson("/api/v1/inventory/batches",
                "productId", productId, "warehouseId", warehouseId, "size", "50");
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode record : page.path("data").path("records")) {
            total = total.add(record.path("quantity").decimalValue());
        }
        return total;
    }

    private JsonNode batchPage(String expiryStatus) throws Exception {
        return getJson("/api/v1/inventory/batches",
                "productId", productId, "warehouseId", warehouseA, "expiryStatus", expiryStatus);
    }

    private void confirm(String base, String id) throws Exception {
        mvc.perform(post(base + "/" + id + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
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
