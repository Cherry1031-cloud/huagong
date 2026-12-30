package com.huagong.erp.platform.system;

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
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SessionTemplateQcTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime() % 100000);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void onlineSessionRefreshDedupAndKickWork() throws Exception {
        String adminToken = login("admin", "Admin@123");
        String[] userCreds = createUserAndLogin("sesskick");
        String username = userCreds[0];
        String userToken = userCreds[1];
        String refreshToken = userCreds[2];
        Long userId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username = ? AND tenant_id = 1",
                Long.class, username);

        JsonNode sessions = getJson(adminToken, "/api/v1/system/sessions?size=200").path("data");
        String sessionId = findSessionByUsername(sessions.path("records"), username);
        assertThat(sessionId).as("online session recorded on login").isNotNull();

        // Refresh token replaces session record instead of duplicating entries
        String refreshBody = mvc.perform(post("/api/v1/auth/refreshToken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode newTokens = objectMapper.readTree(refreshBody).path("data");
        String newAccess = newTokens.path("token").asText();
        String newRefresh = newTokens.path("refreshToken").asText();

        JsonNode afterRefresh = getJson(adminToken, "/api/v1/system/sessions?size=200").path("data").path("records");
        long countForUser = 0;
        for (JsonNode s : afterRefresh) {
            if (String.valueOf(userId).equals(s.path("userId").asText())) {
                countForUser++;
            }
        }
        assertThat(countForUser).isEqualTo(1L);
        String activeSessionId = findSessionByUsername(afterRefresh, username);
        assertThat(activeSessionId).isNotNull();

        // Kick invalidates both access and refresh tokens immediately
        mvc.perform(post("/api/v1/system/sessions/" + activeSessionId + "/kick")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data").value(true));

        mvc.perform(get("/api/v1/auth/getUserInfo").header(AUTH, "Bearer " + newAccess))
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));
        mvc.perform(post("/api/v1/auth/refreshToken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", newRefresh))))
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));

        assertThat(findSessionByUsername(
                getJson(adminToken, "/api/v1/system/sessions?size=200").path("data").path("records"),
                username)).isNull();
    }

    @Test
    void permissionTemplateCrudApplyAndAuditWork() throws Exception {
        String adminToken = login("admin", "Admin@123");

        // R_ADMIN should also hold system:permission-template:manage from V187 menu grant
        Long adminRoleUserId = createUserWithRole("tpl_admin", "R_ADMIN");
        String rAdminToken = loginUsername(adminRoleUserId);
        mvc.perform(get("/api/v1/system/permission-templates").header(AUTH, "Bearer " + rAdminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        long roleId = uniqueId();
        jdbc.update("INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status) VALUES (?, 1, ?, ?, 'ALL', 99, 1)",
                roleId, "R_TPL_" + roleId, "模板测试角色_" + roleId);

        String code = "TPL-" + (SEQ.incrementAndGet());
        Map<String, Object> body = Map.of(
                "code", code, "name", "客户只读模板", "scopeType", "ROLE", "status", 1,
                "items", List.of(
                        Map.of("itemType", "MENU", "itemValue", "crm:customer:query"),
                        Map.of("itemType", "BUTTON", "itemValue", "crm:customer:create"),
                        Map.of("itemType", "DATA_SCOPE", "itemValue", "SELF")));
        String tplRes = mvc.perform(post("/api/v1/system/permission-templates")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String tplId = objectMapper.readTree(tplRes).path("data").asText();

        JsonNode applyData = postJson(adminToken, "/api/v1/system/permission-templates/" + tplId + "/apply",
                Map.of("roleId", String.valueOf(roleId))).path("data");
        assertThat(applyData.path("dataScope").asText()).isEqualTo("SELF");
        assertThat(applyData.path("menuCount").asInt()).isGreaterThanOrEqualTo(2);

        Long queryMenuId = jdbc.queryForObject(
                "SELECT id FROM sys_menu WHERE tenant_id = 1 AND permission = 'crm:customer:query' AND deleted_at IS NULL LIMIT 1",
                Long.class);
        Long granted = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = ? AND menu_id = ?", Long.class, roleId, queryMenuId);
        assertThat(granted).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT data_scope FROM sys_role WHERE id = ?", String.class, roleId))
                .isEqualTo("SELF");

        JsonNode changes = getJson(adminToken, "/api/v1/system/permission-changes?size=10").path("data");
        assertThat(changes.path("total").asLong()).isGreaterThanOrEqualTo(2L);

        // Duplicate code rejected
        mvc.perform(post("/api/v1/system/permission-templates")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    @Test
    void qcHoldBlocksOutboundUntilInspectionPassed() throws Exception {
        String adminToken = login("admin", "Admin@123");
        long suffix = SEQ.incrementAndGet();
        String productId = postOk(adminToken, "/api/v1/inventory/products", Map.of(
                "name", "质检隔离产品_" + suffix, "unit", "桶", "status", 1)).path("data").asText();
        String warehouseId = postOk(adminToken, "/api/v1/inventory/warehouses", Map.of(
                "code", "QCW" + suffix, "name", "质检仓" + suffix, "status", 1)).path("data").asText();
        String batchNo = "QCB-" + suffix;

        String stockInId = postOk(adminToken, "/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "batchNo", batchNo,
                        "quantity", new BigDecimal("10"), "unitPrice", new BigDecimal("50")))))
                .path("data").asText();
        mvc.perform(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        String inspId = postOk(adminToken, "/api/v1/quality/inspections", Map.of(
                "inspectionType", "PURCHASE", "productId", Long.valueOf(productId),
                "productName", "质检隔离产品_" + suffix, "batchNo", batchNo, "quantity", new BigDecimal("10")))
                .path("data").asText();
        assertThat(jdbc.queryForObject(
                "SELECT quality_status FROM inv_stock_batch WHERE product_id = ? AND batch_no = ?",
                String.class, Long.valueOf(productId), batchNo)).isEqualTo("HOLD");

        String outId = postOk(adminToken, "/api/v1/inventory/stock-outs", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "batchNo", batchNo,
                        "quantity", new BigDecimal("2"), "unitPrice", new BigDecimal("50")))))
                .path("data").asText();
        mvc.perform(post("/api/v1/inventory/stock-outs/" + outId + "/confirm").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));

        // Pass inspection releases batch stock and outbound then succeeds
        mvc.perform(put("/api/v1/quality/inspections/" + inspId)
                        .header(AUTH, "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "inspectionType", "PURCHASE", "productId", Long.valueOf(productId),
                                "productName", "质检隔离产品_" + suffix, "batchNo", batchNo,
                                "quantity", new BigDecimal("10"), "status", "PASSED"))))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject(
                "SELECT quality_status FROM inv_stock_batch WHERE product_id = ? AND batch_no = ?",
                String.class, Long.valueOf(productId), batchNo)).isEqualTo("RELEASED");

        mvc.perform(post("/api/v1/inventory/stock-outs/" + outId + "/confirm").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject(
                "SELECT quantity FROM inv_stock_batch WHERE product_id = ? AND batch_no = ?",
                BigDecimal.class, Long.valueOf(productId), batchNo)).isEqualByComparingTo("8");
    }

    private String findSessionByUsername(JsonNode records, String username) {
        for (JsonNode s : records) {
            if (username.equals(s.path("username").asText())) {
                return s.path("sessionId").asText();
            }
        }
        return null;
    }

    private Long createUserWithRole(String prefix, String roleCode) {
        long id = uniqueId();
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

    private String[] createUserAndLogin(String prefix) throws Exception {
        Long id = createUserWithRole(prefix, "R_SALES");
        String username = jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, id);
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("userName", username, "password", "Admin@123"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode data = objectMapper.readTree(body).path("data");
        return new String[]{username, data.path("token").asText(), data.path("refreshToken").asText()};
    }

    private String loginUsername(Long userId) throws Exception {
        String username = jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, userId);
        return login(username, "Admin@123");
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("userName", username, "password", password))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data").path("token").asText();
    }

    private JsonNode getJson(String token, String url) throws Exception {
        String body = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body);
    }

    private JsonNode postJson(String token, String url, Object body) throws Exception {
        String res = mvc.perform(post(url).header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(res);
    }

    private JsonNode postOk(String token, String url, Object body) throws Exception {
        return postJson(token, url, body);
    }

    private static long uniqueId() {
        return (System.nanoTime() & 0x7fffffffL) + 660000000L + SEQ.incrementAndGet();
    }
}
