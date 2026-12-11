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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sales delivery and returns must keep the batch, serial and location
 * sub-ledgers aligned with total inventory.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InventorySubledgerConsistencyTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String token;
    private String productId;
    private String warehouseId;
    private String locationId;
    private String customerId;
    private String contractId;

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();

        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "子账产品_" + suffix(), "unit", "件",
                "purchasePrice", new BigDecimal("60"),
                "salePrice", new BigDecimal("100"), "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "SL_" + suffix(), "name", "子账仓", "status", 1));
        locationId = postForId("/api/v1/inventory/locations", Map.of(
                "warehouseId", warehouseId, "code", "LS_" + suffix(),
                "name", "子账库位", "status", 1));
        customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "子账客户_" + suffix(), "status", 1));
        contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "子账合同_" + suffix(),
                "items", List.of(Map.of(
                        "productId", productId,
                        "productName", "子账产品",
                        "unit", "件",
                        "quantity", new BigDecimal("5"),
                        "unitPrice", new BigDecimal("100"),
                        "costPrice", new BigDecimal("60")))));
        postExpect("/api/v1/sales/contracts/" + contractId + "/submit");
        postExpect("/api/v1/sales/contracts/" + contractId + "/activate");

        String stockInId = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "locationId", locationId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("5"),
                        "unitPrice", new BigDecimal("60"),
                        "batchNo", "B1",
                        "serialNos", List.of("S1", "S2", "S3", "S4", "S5")))));
        postExpect("/api/v1/inventory/stock-ins/" + stockInId + "/confirm");
    }

    @Test
    void deliveryAndReturnKeepBatchSerialAndLocationSubledgersAligned() throws Exception {
        String itemId = getJson("/api/v1/sales/contracts/" + contractId)
                .path("data").path("items").get(0).path("id").asText();
        String deliveryId = postForId("/api/v1/sales/deliveries", Map.of(
                "contractId", contractId,
                "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", itemId,
                        "quantity", new BigDecimal("2")))));
        postExpect("/api/v1/sales/deliveries/" + deliveryId + "/confirm");

        assertThat(inventory()).isEqualByComparingTo("3");
        assertThat(batchTotal()).isEqualByComparingTo("3");
        assertThat(locationTotal()).isEqualByComparingTo("3");
        assertThat(serialCount("IN_STOCK")).isEqualTo(3);
        assertThat(serialCount("OUTBOUND")).isEqualTo(2);

        String returnId = postForId("/api/v1/sales/returns", Map.of(
                "customerId", customerId,
                "contractId", contractId,
                "warehouseId", warehouseId,
                "reason", "子账退回",
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", BigDecimal.ONE,
                        "unitPrice", new BigDecimal("100")))));
        postExpect("/api/v1/sales/returns/" + returnId + "/confirm");

        assertThat(inventory()).isEqualByComparingTo("4");
        assertThat(batchTotal()).isEqualByComparingTo("4");
        assertThat(locationTotal()).isEqualByComparingTo("3");
        assertThat(serialCount("IN_STOCK")).isEqualTo(4);
        assertThat(serialCount("OUTBOUND")).isEqualTo(1);
    }

    private BigDecimal inventory() {
        return jdbc.queryForObject("""
                SELECT quantity FROM inv_inventory
                 WHERE tenant_id = 1 AND product_id = ? AND warehouse_id = ?
                """, BigDecimal.class, Long.valueOf(productId), Long.valueOf(warehouseId));
    }

    private BigDecimal batchTotal() {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0) FROM inv_stock_batch
                 WHERE tenant_id = 1 AND product_id = ? AND warehouse_id = ?
                """, BigDecimal.class, Long.valueOf(productId), Long.valueOf(warehouseId));
    }

    private BigDecimal locationTotal() {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0) FROM inv_location_stock
                 WHERE tenant_id = 1 AND product_id = ? AND warehouse_id = ?
                """, BigDecimal.class, Long.valueOf(productId), Long.valueOf(warehouseId));
    }

    private int serialCount(String status) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM inv_serial_number
                 WHERE tenant_id = 1 AND product_id = ? AND status = ?
                """, Integer.class, Long.valueOf(productId), status);
        return count == null ? 0 : count;
    }

    private void postExpect(String url) throws Exception {
        mvc.perform(post(url).header(AUTH, "Bearer " + token))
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
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
