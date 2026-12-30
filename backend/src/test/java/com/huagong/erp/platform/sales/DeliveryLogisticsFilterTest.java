package com.huagong.erp.platform.sales;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DeliveryLogisticsFilterTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void logisticsStatusFilterAppliesInSql() throws Exception {
        String adminToken = login("admin", "Admin@123");
        String productId = postOk(adminToken, "/api/v1/inventory/products", Map.of(
                "name", "物流筛选品_" + System.nanoTime(), "unit", "件",
                "salePrice", 100, "purchasePrice", 40, "status", 1)).path("data").asText();
        String warehouseId = postOk(adminToken, "/api/v1/inventory/warehouses", Map.of(
                "code", "LF" + (System.nanoTime() % 100000000L), "name", "物流筛选仓", "status", 1)).path("data").asText();
        String stockInId = postOk(adminToken, "/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", 20, "unitPrice", 40)))).path("data").asText();
        mvc.perform(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        String customerId = postOk(adminToken, "/api/v1/crm/customers", Map.of(
                "name", "物流筛选客户", "status", 1)).path("data").asText();
        String contractId = postOk(adminToken, "/api/v1/sales/contracts", Map.of(
                "customerId", customerId, "title", "物流筛选合同", "taxRate", 0,
                "items", List.of(Map.of("productId", productId, "productName", "物流筛选品", "unit", "件",
                        "quantity", 10, "unitPrice", 100, "costPrice", 40)))).path("data").asText();
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        List<Long> pendingIds = jdbc.queryForList(
                "SELECT id FROM sys_approval_instance WHERE biz_type = 'CONTRACT' AND biz_id = ? AND status = 'PENDING' ORDER BY id DESC LIMIT 1",
                Long.class, Long.valueOf(contractId));
        for (Long id : pendingIds) {
            mvc.perform(post("/api/v1/approvals/" + id + "/approve")
                            .header(AUTH, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("comment", "同意"))))
                    .andExpect(jsonPath("$.code").value("0000"));
        }
        if (!"ACTIVE".equals(jdbc.queryForObject("SELECT status FROM sal_contract WHERE id = ?", String.class, Long.valueOf(contractId)))) {
            mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate").header(AUTH, "Bearer " + adminToken))
                    .andExpect(jsonPath("$.code").value("0000"));
        }
        String contractItemId = getJson(adminToken, "/api/v1/sales/contracts/" + contractId)
                .path("data").path("items").get(0).path("id").asText();

        String d1 = postOk(adminToken, "/api/v1/sales/deliveries", Map.of(
                "contractId", contractId, "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", contractItemId, "quantity", 2)))).path("data").asText();
        String d2 = postOk(adminToken, "/api/v1/sales/deliveries", Map.of(
                "contractId", contractId, "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", contractItemId, "quantity", 2)))).path("data").asText();
        for (String id : List.of(d1, d2)) {
            mvc.perform(post("/api/v1/sales/deliveries/" + id + "/confirm").header(AUTH, "Bearer " + adminToken))
                    .andExpect(jsonPath("$.code").value("0000"));
        }
        mvc.perform(post("/api/v1/sales/deliveries/" + d2 + "/ship")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("logisticsCompany", "顺丰", "trackingNo", "SF1"))))
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(ids(getJson(adminToken, "/api/v1/sales/deliveries?status=CONFIRMED&logisticsStatus=PENDING&size=50")))
                .contains(d1).doesNotContain(d2);
        assertThat(ids(getJson(adminToken, "/api/v1/sales/deliveries?logisticsStatus=SHIPPED&size=50")))
                .contains(d2).doesNotContain(d1);
    }

    private List<String> ids(JsonNode page) {
        List<String> list = new java.util.ArrayList<>();
        for (JsonNode n : page.path("data").path("records")) list.add(n.path("id").asText());
        return list;
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data").path("token").asText();
    }

    private JsonNode getJson(String token, String url) throws Exception {
        String body = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body);
    }

    private JsonNode postOk(String token, String url, Object body) throws Exception {
        String res = mvc.perform(post(url).header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(res);
    }
}
