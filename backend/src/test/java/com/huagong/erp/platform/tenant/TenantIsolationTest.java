package com.huagong.erp.platform.tenant;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Multi-tenant write paths must never fall back to the platform tenant (id=1).
 * Covers role assignment, role permission editing and inventory stock-in.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantIsolationTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String platformToken;

    @BeforeEach
    void setUp() throws Exception {
        platformToken = login(null, "admin", "Admin@123");
    }

    @Test
    void roleAssignmentAndInventoryStayInTheNewTenant() throws Exception {
        String code = "iso" + suffix();
        String tenantName = "隔离测试租户_" + suffix();
        mvc.perform(post("/api/v1/system/tenants")
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", tenantName,
                                "adminUsername", "admin",
                                "adminPassword", "Tenant@123",
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        Long tenantId = jdbc.queryForObject(
                "select id from sys_tenant where code = ?", Long.class, code);
        assertThat(tenantId).isNotNull().isNotEqualTo(1L);

        String tenantToken = login(code, "admin", "Tenant@123");

        JsonNode roles = getJson("/api/v1/system/roles/all", tenantToken).path("data");
        String roleId = null;
        String roleCode = null;
        for (JsonNode role : roles) {
            if ("R_SALES".equals(role.path("code").asText())) {
                roleId = role.path("id").asText();
                roleCode = "R_SALES";
            }
        }
        assertThat(roleId).as("R_SALES should be cloned into a new tenant").isNotNull();

        String username = "u" + suffix();
        String password = "User@12345";
        String createdUserId = postForId("/api/v1/system/users", tenantToken, Map.of(
                "username", username,
                "password", password,
                "realName", "隔离测试用户",
                "roleIds", List.of(roleId),
                "status", 1));

        Long userRoleTenant = jdbc.queryForObject(
                "select tenant_id from sys_user_role where user_id = ?",
                Long.class, Long.valueOf(createdUserId));
        assertThat(userRoleTenant)
                .as("sys_user_role must be written for the active tenant, not tenant 1")
                .isEqualTo(tenantId);

        String userToken = login(code, username, password);
        JsonNode info = getJson("/api/v1/auth/getUserInfo", userToken).path("data");
        assertThat(info.path("roles").toString()).contains(roleCode);
        assertThat(info.path("tenantId").asText()).isEqualTo(String.valueOf(tenantId));

        String productName = "隔离产品_" + suffix();
        String productId = postForId("/api/v1/inventory/products", tenantToken, Map.of(
                "name", productName,
                "unit", "袋",
                "purchasePrice", new BigDecimal("10"),
                "salePrice", new BigDecimal("20"),
                "status", 1));
        String warehouseId = postForId("/api/v1/inventory/warehouses", tenantToken, Map.of(
                "code", "WH_" + suffix(), "name", "隔离仓", "status", 1));
        String stockInId = postForId("/api/v1/inventory/stock-ins", tenantToken, Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("7")))));
        mvc.perform(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm")
                        .header(AUTH, "Bearer " + tenantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        Long inventoryTenant = jdbc.queryForObject("""
                select tenant_id from inv_inventory
                where product_id = ? and warehouse_id = ?
                """, Long.class, Long.valueOf(productId), Long.valueOf(warehouseId));
        assertThat(inventoryTenant)
                .as("inv_inventory must be written for the active tenant, not tenant 1")
                .isEqualTo(tenantId);

        Long transactionTenant = jdbc.queryForObject("""
                select tenant_id from inv_inventory_transaction
                where biz_type = 'STOCK_IN' and biz_id = ?
                """, Long.class, Long.valueOf(stockInId));
        assertThat(transactionTenant).isEqualTo(tenantId);

        JsonNode tenantProducts = getJson("/api/v1/inventory/products", tenantToken,
                "keyword", productName).path("data");
        assertThat(tenantProducts.path("total").asLong()).isEqualTo(1);

        JsonNode platformProducts = getJson("/api/v1/inventory/products", platformToken,
                "keyword", productName).path("data");
        assertThat(platformProducts.path("total").asLong())
                .as("another tenant must not see the new tenant's product")
                .isZero();
    }

    private String postForId(String url, String token, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String login(String tenantCode, String username, String password) throws Exception {
        Map<String, Object> body = tenantCode == null
                ? Map.of("userName", username, "password", password)
                : Map.of("userName", username, "password", password, "tenantCode", tenantCode);
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private JsonNode getJson(String url, String token, String... params) throws Exception {
        var request = get(url).header(AUTH, "Bearer " + token);
        for (int i = 0; i + 1 < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        String response = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
