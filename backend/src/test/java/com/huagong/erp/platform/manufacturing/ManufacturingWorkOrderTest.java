package com.huagong.erp.platform.manufacturing;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ManufacturingWorkOrderTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String token;

    @BeforeEach
    void login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void workOrderCompletionWritesBatchLinks() throws Exception {
        String suffix = suffix();
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "生产成品_" + suffix, "unit", "件",
                "purchasePrice", new BigDecimal("10"), "status", 1));
        String warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "MFG_" + suffix, "name", "生产仓_" + suffix, "status", 1));
        String bomId = postForId("/api/v1/manufacturing/boms", Map.of(
                "code", "BOM-" + suffix,
                "productId", productId,
                "productName", "生产成品_" + suffix,
                "version", "V1",
                "items", List.of(Map.of(
                        "componentName", "原料A", "quantity", new BigDecimal("2"),
                        "lossRate", new BigDecimal("0.1")))));
        mvc.perform(post("/api/v1/manufacturing/boms/" + bomId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        String orderId = postForId("/api/v1/manufacturing/work-orders", Map.of(
                "bomId", bomId,
                "warehouseId", warehouseId,
                "plannedQuantity", new BigDecimal("10"),
                "plannedStart", "2026-12-15",
                "plannedEnd", "2026-12-20",
                "priority", 2));
        mvc.perform(post("/api/v1/manufacturing/work-orders/" + orderId + "/release")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode detail = getJson("/api/v1/manufacturing/work-orders/" + orderId).path("data");
        assertThat(detail.path("materials").size()).isEqualTo(1);
        assertThat(detail.path("materials").get(0).path("required_quantity").decimalValue())
                .isEqualByComparingTo("22");

        mvc.perform(post("/api/v1/manufacturing/work-orders/" + orderId + "/start")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String componentId = detail.path("materials").get(0).path("component_id").isNull()
                ? "0" : detail.path("materials").get(0).path("component_id").asText();
        if (!"0".equals(componentId)) {
            mvc.perform(post("/api/v1/manufacturing/work-orders/" + orderId + "/issues")
                            .header(AUTH, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "componentId", componentId,
                                    "quantity", new BigDecimal("5")))))
                    .andExpect(jsonPath("$.code").value("0000"));
        }

        mvc.perform(post("/api/v1/manufacturing/work-orders/" + orderId + "/complete")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "completedQuantity", new BigDecimal("10"),
                                "sourceBatchNo", "RAW-" + suffix,
                                "finishedBatchNo", "FIN-" + suffix))))
                .andExpect(jsonPath("$.code").value("0000"));

        Long manufacturingLinks = jdbc.queryForObject("""
                SELECT COUNT(*) FROM mfg_batch_link WHERE work_order_id = ?
                """, Long.class, Long.valueOf(orderId));
        assertThat(manufacturingLinks).isEqualTo(1);
        Long inventoryLinks = jdbc.queryForObject("""
                SELECT COUNT(*) FROM inv_batch_link
                 WHERE source_batch_no = ? AND target_batch_no = ?
                """, Long.class, "RAW-" + suffix, "FIN-" + suffix);
        assertThat(inventoryLinks).isEqualTo(1);
        java.math.BigDecimal finishedStock = jdbc.queryForObject("""
                SELECT quantity FROM inv_inventory WHERE product_id = ? AND warehouse_id = ?
                """, java.math.BigDecimal.class, Long.valueOf(productId), Long.valueOf(warehouseId));
        assertThat(finishedStock).isEqualByComparingTo("10");
    }

    @Test
    void explodedBomUsesMultipleLevels() throws Exception {
        String suffix = suffix();
        String subBomId = postForId("/api/v1/manufacturing/boms", Map.of(
                "code", "SUB-" + suffix, "productName", "半成品",
                "version", "V1",
                "items", List.of(Map.of("componentName", "原料Z", "quantity", 2))));
        mvc.perform(post("/api/v1/manufacturing/boms/" + subBomId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String parentId = postForId("/api/v1/manufacturing/boms", Map.of(
                "code", "PAR-" + suffix, "productName", "成品",
                "version", "V1",
                "items", List.of(Map.of(
                        "componentName", "半成品", "quantity", 3,
                        "subBomId", subBomId))));
        mvc.perform(post("/api/v1/manufacturing/boms/" + parentId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode exploded = getJson("/api/v1/manufacturing/boms/" + parentId
                + "/exploded?quantity=2").path("data");
        assertThat(exploded.size()).isEqualTo(2);
        assertThat(exploded.get(0).path("quantity").decimalValue()).isEqualByComparingTo("6");
        assertThat(exploded.get(1).path("quantity").decimalValue()).isEqualByComparingTo("12");
        assertThat(exploded.get(1).path("level").asInt()).isEqualTo(1);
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
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
