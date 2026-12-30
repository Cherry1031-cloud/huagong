package com.huagong.erp.platform.approval;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.approval.enabled=true")
@AutoConfigureMockMvc
@Transactional
class AuditFixesRegressionTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void expenseWithdrawAndApproverAttachmentAccessWork() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long salesUserId = createUserWithRole("exp_owner", "R_SALES");
        String salesToken = loginUsername(salesUserId);

        // BizRecordGuard regression: SELF-scoped sales can query shared PRODUCT attachments.
        String productId = postOk(adminToken, "/api/v1/inventory/products", Map.of(
                "name", "共享附件产品_" + salesUserId, "unit", "件", "status", 1)).path("data").asText();
        mvc.perform(get("/api/v1/files/attachments").param("bizType", "PRODUCT").param("bizId", productId)
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value("0000"));

        String expenseId = postOk(salesToken, "/api/v1/finance/expenses", Map.of(
                "title", "报销闭环测试_" + salesUserId, "expenseDate", YearMonth.now() + "-01",
                "items", List.of(Map.of("amount", new BigDecimal("200"), "category", "差旅"))))
                .path("data").asText();
        MockMultipartFile file = new MockMultipartFile(
                "file", "expense-receipt.txt", "text/plain", "发票附件内容".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/v1/files/attachments").file(file)
                        .param("bizType", "EXPENSE").param("bizId", expenseId)
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/finance/expenses/" + expenseId + "/submit")
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject("SELECT status FROM fin_expense WHERE id = ?", String.class,
                Long.valueOf(expenseId))).isEqualTo("SUBMITTED");

        String instanceId = jdbc.queryForObject(
                "SELECT id FROM sys_approval_instance WHERE biz_type = 'EXPENSE_REIMBURSEMENT' AND biz_id = ? AND status = 'PENDING'",
                String.class, Long.valueOf(expenseId));
        // Approver (admin token) sees linked EXPENSE attachments without owning the expense module record.
        JsonNode attachments = getJson(adminToken, "/api/v1/approvals/" + instanceId + "/attachments");
        assertThat(attachments.path("data").size()).isEqualTo(1);
        String fileId = attachments.path("data").get(0).path("fileId").asText();
        mvc.perform(get("/api/v1/files/" + fileId).header(AUTH, "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Withdraw returns to DRAFT and cancels instance.
        mvc.perform(post("/api/v1/finance/expenses/" + expenseId + "/withdraw")
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject("SELECT status FROM fin_expense WHERE id = ?", String.class,
                Long.valueOf(expenseId))).isEqualTo("DRAFT");
        assertThat(jdbc.queryForObject("SELECT status FROM sys_approval_instance WHERE id = ?", String.class,
                Long.valueOf(instanceId))).isEqualTo("CANCELLED");
    }

    @Test
    void purchaseOrderWithdrawReturnsToDraft() throws Exception {
        String adminToken = login("admin", "Admin@123");
        mvc.perform(post("/api/v1/approval-flows")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "PURCHASE_ORDER", "name", "撤回测试采购流", "minAmount", 0,
                                "enabled", 1, "steps", List.of(Map.of("roleCode", "R_SUPER"))))))
                .andExpect(jsonPath("$.code").value("0000"));

        String supplierId = postOk(adminToken, "/api/v1/purchase/suppliers",
                Map.of("name", "撤回供应商", "status", 1)).path("data").asText();
        String productId = postOk(adminToken, "/api/v1/inventory/products",
                Map.of("name", "撤回采购品", "unit", "袋", "status", 1)).path("data").asText();
        String orderId = postOk(adminToken, "/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of("productId", productId, "quantity", 5, "unitPrice", 20))))
                .path("data").asText();

        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/withdraw").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject("SELECT status FROM pur_order WHERE id = ?", String.class,
                Long.valueOf(orderId))).isEqualTo("DRAFT");
    }

    @Test
    void manufacturingRejectsDraftIssueAndSupportsPartialCompletion() throws Exception {
        String adminToken = login("admin", "Admin@123");
        String productId = postOk(adminToken, "/api/v1/inventory/products", Map.of(
                "name", "部分完工产品_" + System.nanoTime(), "unit", "件", "purchasePrice", 10, "status", 1))
                .path("data").asText();
        String warehouseId = postOk(adminToken, "/api/v1/inventory/warehouses", Map.of(
                "code", "WH" + System.nanoTime(), "name", "部分完工仓", "status", 1)).path("data").asText();
        String bomId = postOk(adminToken, "/api/v1/manufacturing/boms", Map.of(
                "code", "BOM-P" + System.nanoTime(), "productId", productId, "productName", "部分完工产品",
                "version", "V1", "items", List.of(Map.of("componentName", "原料X", "quantity", 2))))
                .path("data").asText();
        mvc.perform(post("/api/v1/manufacturing/boms/" + bomId + "/activate").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        String orderId = postOk(adminToken, "/api/v1/manufacturing/work-orders", Map.of(
                "bomId", bomId, "warehouseId", warehouseId, "plannedQuantity", 10,
                "plannedStart", "2026-12-01", "plannedEnd", "2026-12-20", "priority", 2)).path("data").asText();

        mvc.perform(post("/api/v1/manufacturing/work-orders/" + orderId + "/issues")
                        .header(AUTH, "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("componentId", productId, "quantity", 1))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/manufacturing/work-orders/" + orderId + "/release").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/manufacturing/work-orders/" + orderId + "/start").header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/manufacturing/work-orders/" + orderId + "/complete")
                        .header(AUTH, "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("completedQuantity", 3))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode mid = getJson(adminToken, "/api/v1/manufacturing/work-orders/" + orderId).path("data");
        assertThat(mid.path("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(mid.path("completed_quantity").decimalValue()).isEqualByComparingTo("3");

        mvc.perform(post("/api/v1/manufacturing/work-orders/" + orderId + "/complete")
                        .header(AUTH, "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("completedQuantity", 7))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode done = getJson(adminToken, "/api/v1/manufacturing/work-orders/" + orderId).path("data");
        assertThat(done.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(done.path("completed_quantity").decimalValue()).isEqualByComparingTo("10");
    }

    @Test
    void payrollPayPostsLedgerVoucher() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long userId = createUserWithRole("pay_voucher", "R_SALES");
        mvc.perform(post("/api/v1/performance/salary-configs")
                        .header(AUTH, "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId, "baseSalary", new BigDecimal("8000"), "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        String period = YearMonth.now().toString();
        mvc.perform(post("/api/v1/performance/payrolls/generate")
                        .header(AUTH, "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("period", period))))
                .andExpect(jsonPath("$.code").value("0000"));
        Long payrollId = jdbc.queryForObject(
                "SELECT id FROM hr_payroll WHERE tenant_id = 1 AND user_id = ? AND period = ?",
                Long.class, userId, period);
        assertThat(payrollId).isNotNull();

        mvc.perform(post("/api/v1/performance/payrolls/" + payrollId + "/pay")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        Long voucherCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = 1 AND source_type = 'PAYROLL_PAYMENT' AND source_id = ?",
                Long.class, payrollId);
        assertThat(voucherCount).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT paid_at FROM hr_payroll WHERE id = ?", Object.class, payrollId))
                .isNotNull();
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
