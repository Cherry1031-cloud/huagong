package com.huagong.erp.platform.route;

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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.approval.enabled=true")
@AutoConfigureMockMvc
@Transactional
class RoleDutyMenuAndBossStockActionTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void roleMenusMatchDutyDesignWithoutRevokingIntendedApiPermissions() throws Exception {
        Long salesId = createUserWithRole("duty_sales", "R_SALES");
        String salesToken = loginUsername(salesId);
        List<String> salesRoutes = routeNames(salesToken);
        assertThat(salesRoutes).doesNotContain("sales_delivery", "sales_return", "mobile", "mobile_home");
        assertThat(salesRoutes).contains("sales_contract", "approval_center");
        // V185 intended draft permissions are preserved even though the shipping menu is hidden.
        List<String> salesButtons = buttons(salesToken);
        assertThat(salesButtons).contains("sal:delivery:query", "sal:delivery:create");
        assertThat(salesButtons).doesNotContain("sal:delivery:confirm", "sal:return:confirm");

        // Sales manager still sees shipping & return menus.
        Long managerId = createUserWithRole("duty_manager", "R_SALES");
        Long managerRoleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE tenant_id = 1 AND code = 'R_SALES_MANAGER' LIMIT 1", Long.class);
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)", managerId, managerRoleId);
        List<String> managerRoutes = routeNames(loginUsername(managerId));
        assertThat(managerRoutes).contains("sales_delivery", "sales_return");

        // R_STOCK: no sales menus, no empty system folder, no mobile H5, keeps quality/approval/expense.
        Long stockId = createUserWithRole("duty_stock", "R_STOCK");
        String stockToken = loginUsername(stockId);
        List<String> stockRoutes = routeNames(stockToken);
        assertThat(stockRoutes).doesNotContain("sales_delivery", "sales", "system", "mobile", "mobile_home");
        assertThat(stockRoutes).contains("quality_inspection", "approval_center", "finance_expense");
        List<String> stockButtons = buttons(stockToken);
        assertThat(stockButtons).contains("system:file:upload", "system:file:download", "qua:inspection:query", "approval:act");
        assertThat(stockButtons).doesNotContain("sal:delivery:create", "crm:followup:query", "fin:receivable:query");

        // R_PURCHASE: clean menus and no stray mobile-only permissions; approval and file perms remain.
        Long purchaseId = createUserWithRole("duty_purchase", "R_PURCHASE");
        String purchaseToken = loginUsername(purchaseId);
        List<String> purchaseRoutes = routeNames(purchaseToken);
        assertThat(purchaseRoutes).doesNotContain("system", "mobile", "mobile_home", "sales_delivery");
        assertThat(purchaseRoutes).contains("quality_inspection", "approval_center", "finance_expense");
        List<String> purchaseButtons = buttons(purchaseToken);
        assertThat(purchaseButtons).contains("system:file:upload", "approval:query", "approval:act");
        assertThat(purchaseButtons).doesNotContain("crm:followup:query", "fin:receivable:query");
    }

    @Test
    void pureAdminBossCanConfirmPurchaseReceiptAndSalesDelivery() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long bossId = createUserWithRole("duty_boss", "R_ADMIN");
        String bossToken = loginUsername(bossId);

        String productId = postOk(adminToken, "/api/v1/inventory/products", Map.of(
                "name", "老板收货品_" + System.nanoTime(), "unit", "件",
                "salePrice", 100, "purchasePrice", 50, "status", 1)).path("data").asText();
        String warehouseId = postOk(adminToken, "/api/v1/inventory/warehouses", Map.of(
                "code", "BW" + (System.nanoTime() % 100000000L), "name", "老板收货仓", "status", 1)).path("data").asText();

        // --- Purchase receipt by boss (R_ADMIN) ---
        String supplierId = postOk(adminToken, "/api/v1/purchase/suppliers", Map.of(
                "name", "老板收货供应商_" + System.nanoTime(), "status", 1)).path("data").asText();
        String orderId = postOk(adminToken, "/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of("productId", productId, "quantity", 5, "unitPrice", 50))))
                .path("data").asText();
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        Long poApproval = firstLong(
                "SELECT id FROM sys_approval_instance WHERE biz_type = 'PURCHASE_ORDER' AND biz_id = ? AND status = 'PENDING' LIMIT 1",
                Long.valueOf(orderId));
        if (poApproval != null) {
            mvc.perform(post("/api/v1/approvals/" + poApproval + "/approve")
                            .header(AUTH, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("comment", "同意"))))
                    .andExpect(jsonPath("$.code").value("0000"));
        }
        assertThat(jdbc.queryForObject("SELECT status FROM pur_order WHERE id = ?", String.class, Long.valueOf(orderId)))
                .isEqualTo("CONFIRMED");

        // Mobile endpoints used by the new App screen:
        JsonNode whOptions = getJson(bossToken, "/api/v1/inventory/warehouses/options").path("data");
        assertThat(whOptions.size()).isGreaterThan(0);
        getJson(bossToken, "/api/v1/purchase/orders?status=CONFIRMED&size=50");

        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + bossToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("warehouseId", Long.valueOf(warehouseId)))))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject("SELECT status FROM pur_order WHERE id = ?", String.class, Long.valueOf(orderId)))
                .isEqualTo("RECEIVED");
        BigDecimal stockQty = jdbc.queryForObject(
                "SELECT quantity FROM inv_inventory WHERE warehouse_id = ? AND product_id = ?",
                BigDecimal.class, Long.valueOf(warehouseId), Long.valueOf(productId));
        assertThat(stockQty).isEqualByComparingTo("5");

        // --- Sales outbound confirm by boss (R_ADMIN) ---
        String customerId = postOk(adminToken, "/api/v1/crm/customers", Map.of(
                "name", "老板出库客户_" + System.nanoTime(), "status", 1)).path("data").asText();
        String contractId = postOk(adminToken, "/api/v1/sales/contracts", Map.of(
                "customerId", customerId, "title", "老板出库合同_" + System.nanoTime(), "taxRate", 0,
                "items", List.of(Map.of("productId", productId, "productName", "老板收货品", "unit", "件",
                        "quantity", 5, "unitPrice", 100, "costPrice", 50)))).path("data").asText();
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        Long cApproval = firstLong(
                "SELECT id FROM sys_approval_instance WHERE biz_type = 'CONTRACT' AND biz_id = ? AND status = 'PENDING' ORDER BY id DESC LIMIT 1",
                Long.valueOf(contractId));
        if (cApproval != null) {
            mvc.perform(post("/api/v1/approvals/" + cApproval + "/approve")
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
        String draftId = postOk(adminToken, "/api/v1/sales/deliveries", Map.of(
                "contractId", contractId, "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", contractItemId, "quantity", 2)))).path("data").asText();

        getJson(bossToken, "/api/v1/sales/deliveries?status=DRAFT&size=50");
        mvc.perform(post("/api/v1/sales/deliveries/" + draftId + "/confirm").header(AUTH, "Bearer " + bossToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject("SELECT status FROM sal_delivery WHERE id = ?", String.class, Long.valueOf(draftId)))
                .isEqualTo("CONFIRMED");

        // Optional ship registration from App also works for R_ADMIN.
        mvc.perform(post("/api/v1/sales/deliveries/" + draftId + "/ship")
                        .header(AUTH, "Bearer " + bossToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("logisticsCompany", "顺丰", "trackingNo", "SF1001"))))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private Long firstLong(String sql, Object... args) {
        List<Long> rows = jdbc.queryForList(sql, Long.class, args);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<String> routeNames(String token) throws Exception {
        JsonNode routes = getJson(token, "/api/v1/route/getUserRoutes").path("data").path("routes");
        List<String> names = new ArrayList<>();
        collectNames(routes, names);
        return names;
    }

    private List<String> buttons(String token) throws Exception {
        List<String> list = new ArrayList<>();
        for (JsonNode b : getJson(token, "/api/v1/auth/getUserInfo").path("data").path("buttons")) {
            list.add(b.asText());
        }
        return list;
    }

    private void collectNames(JsonNode routes, List<String> out) {
        if (!routes.isArray()) return;
        for (JsonNode r : routes) {
            out.add(r.path("name").asText());
            collectNames(r.path("children"), out);
        }
    }

    private Long createUserWithRole(String prefix, String roleCode) {
        long id = (System.nanoTime() & 0xffffffffL) + 880000000L;
        String username = prefix + "_" + String.valueOf(id).substring(String.valueOf(id).length() - 7);
        String adminHash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = 1000", String.class);
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, dept_id, status, must_change_password)
                VALUES (?, 1, ?, ?, ?, 101, 1, 0)
                """, id, username, adminHash, prefix + "测试");
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE tenant_id = 1 AND code = ? LIMIT 1", Long.class, roleCode);
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)", id, roleId);
        return id;
    }

    private String loginUsername(Long userId) throws Exception {
        String username = jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, userId);
        return login(username, "Admin@123");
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
