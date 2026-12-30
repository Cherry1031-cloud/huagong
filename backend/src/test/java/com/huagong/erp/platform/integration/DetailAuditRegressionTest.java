package com.huagong.erp.platform.integration;

import com.huagong.erp.common.idempotency.IdempotencyService;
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
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fine-detail regression coverage for:
 *  1. Idempotency three-state semantics (in-flight conflict / completed replay success without duplicate write / failure releases key).
 *  2. Receivable receipt approval attributing sal_receipt_record.received_by to the applicant (not approver).
 *  3. Approval withdraw cleaning approvers' pending notifications and business status back to DRAFT.
 */
@SpringBootTest(properties = "app.approval.enabled=true")
@AutoConfigureMockMvc
@Transactional
class DetailAuditRegressionTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private IdempotencyService idempotencyService;

    @Autowired
    private com.huagong.erp.platform.notification.service.NotificationService notificationService;

    @Test
    void idempotencyReplaySemanticsPreventStuckOfflineQueueAndDoubleWrite() throws Exception {
        Long salesId = createUserWithRole("detail_idem", "R_SALES");
        String token = loginUsername(salesId);

        // 1) In-flight key (processing state, not completed) -> conflict, never executes business.
        String inflightKey = "inflight-" + UUID.randomUUID();
        String inflightScoped = salesId + ":" + inflightKey;
        assertThat(idempotencyService.acquire(inflightScoped)).isTrue();
        try {
            mvc.perform(post("/api/v1/finance/expenses").header(AUTH, "Bearer " + token)
                            .header("Idempotency-Key", inflightKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(validExpense("inflight"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));
        } finally {
            idempotencyService.release(inflightScoped);
        }
        Integer afterInflight = jdbc.queryForObject(
                "SELECT COUNT(*) FROM fin_expense WHERE applicant_id = ? AND deleted_at IS NULL", Integer.class, salesId);
        assertThat(afterInflight).isZero();

        // 2) Successful request with key: simulate lost response -> retry with same key must return
        // code=0000 (so App offline queue dequeues) and must NOT insert a second expense row.
        String okKey = "done-" + UUID.randomUUID();
        String okScoped = salesId + ":" + okKey;
        try {
            String first = mvc.perform(post("/api/v1/finance/expenses").header(AUTH, "Bearer " + token)
                            .header("Idempotency-Key", okKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(validExpense("first"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0000"))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(first).contains("\"code\":\"0000\"");

            mvc.perform(post("/api/v1/finance/expenses").header(AUTH, "Bearer " + token)
                            .header("Idempotency-Key", okKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(validExpense("first"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0000"));

            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM fin_expense WHERE applicant_id = ? AND deleted_at IS NULL", Integer.class, salesId);
            assertThat(count).isEqualTo(1);
        } finally {
            idempotencyService.release(okScoped);
        }

        // 3) Failed business validation must release key so corrected retry with same key succeeds.
        String retryKey = "retry-" + UUID.randomUUID();
        String retryScoped = salesId + ":" + retryKey;
        try {
            mvc.perform(post("/api/v1/finance/expenses").header(AUTH, "Bearer " + token)
                            .header("Idempotency-Key", retryKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"bad\",\"expenseDate\":\"" + YearMonth.now() + "-01\",\"items\":[]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));

            mvc.perform(post("/api/v1/finance/expenses").header(AUTH, "Bearer " + token)
                            .header("Idempotency-Key", retryKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(validExpense("retry"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0000"));
        } finally {
            idempotencyService.release(retryScoped);
        }
    }

    @Test
    void receiptApprovalCreditsApplicantAndWithdrawCleansNotifications() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long financeId = createUserWithRole("detail_fin", "R_FINANCE");
        String financeToken = loginUsername(financeId);
        Long salesId = createUserWithRole("detail_sales", "R_SALES");
        String salesToken = loginUsername(salesId);

        // Create a customer via admin, then an open payment plan row directly.
        String customerId = postOk(adminToken, "/api/v1/crm/customers", Map.of(
                "name", "收款归属客户_" + System.nanoTime(), "level", "NORMAL")).path("data").asText();
        long planId = (System.nanoTime() & 0xffffffffL) + 770000000L;
        jdbc.update("""
                INSERT INTO sal_payment_plan (id, tenant_id, contract_id, customer_id, seq, plan_date, ratio, amount, received_amount, status, source_type)
                VALUES (?, 1, NULL, ?, 1, ?, 1.0000, 1000.0000, 0, 'PENDING', 'OPENING')
                """, planId, Long.valueOf(customerId), LocalDate.now().plusDays(10));

        // Enable RECEIVABLE_RECEIVE flow inside this rollback-only transaction.
        jdbc.update("UPDATE sys_approval_flow SET enabled = 1, min_amount = 0 WHERE tenant_id = 1 AND biz_type = 'RECEIVABLE_RECEIVE'");

        String submitRes = mvc.perform(post("/api/v1/finance/receivables/" + planId + "/receive")
                        .header(AUTH, "Bearer " + financeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":300,\"remark\":\"部分回款\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(objectMapper.readTree(submitRes).path("data").path("status").asText()).isEqualTo("PENDING_APPROVAL");

        Long approvalId = jdbc.queryForObject(
                "SELECT id FROM sys_approval_instance WHERE biz_type = 'RECEIVABLE_RECEIVE' AND biz_id = ? AND status = 'PENDING' LIMIT 1",
                Long.class, planId);
        assertThat(approvalId).isNotNull();

        // Boss (admin, id=1000) approves: receipt.received_by must be financeId (applicant), not 1000.
        mvc.perform(post("/api/v1/approvals/" + approvalId + "/approve")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"同意收款\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        Long receivedBy = jdbc.queryForObject(
                "SELECT received_by FROM sal_receipt_record WHERE plan_id = ? AND deleted_at IS NULL ORDER BY id DESC LIMIT 1",
                Long.class, planId);
        assertThat(receivedBy).isEqualTo(financeId);
        assertThat(jdbc.queryForObject("SELECT received_amount FROM sal_payment_plan WHERE id = ?", java.math.BigDecimal.class, planId))
                .isEqualByComparingTo("300");

        // Withdraw flow: submit expense as sales, let notifications sync, then withdraw and verify cleanup.
        jdbc.update("UPDATE sys_approval_flow SET enabled = 1, min_amount = 0 WHERE tenant_id = 1 AND biz_type = 'EXPENSE_REIMBURSEMENT'");
        String expenseId = postOk(salesToken, "/api/v1/finance/expenses", validExpense("withdraw"))
                .path("data").asText();
        mvc.perform(post("/api/v1/finance/expenses/" + expenseId + "/submit").header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value("0000"));
        Long expenseApproval = jdbc.queryForObject(
                "SELECT id FROM sys_approval_instance WHERE biz_type = 'EXPENSE_REIMBURSEMENT' AND biz_id = ? AND status = 'PENDING' LIMIT 1",
                Long.class, Long.valueOf(expenseId));

        // Trigger pending notification scan as admin so approver todo rows exist.
        jdbc.update("DELETE FROM sys_notification WHERE tenant_id = 1 AND type = 'APPROVAL_PENDING'");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/notifications")
                        .param("current", "1").param("size", "10").header(AUTH, "Bearer " + adminToken))
                .andExpect(status().isOk());
        Integer before = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_notification WHERE tenant_id = 1 AND type = 'APPROVAL_PENDING' AND biz_id = ?",
                Integer.class, expenseApproval);
        assertThat(before).isNotNull().isGreaterThan(0);

        mvc.perform(post("/api/v1/approvals/" + expenseApproval + "/withdraw").header(AUTH, "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
        // AFTER_COMMIT listener runs on transaction commit in real HTTP requests; invoke it explicitly
        // here because this rollback-only test transaction never commits.
        notificationService.finishApprovalNotifications(expenseApproval, "CANCELLED", null);

        Integer after = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_notification WHERE tenant_id = 1 AND type = 'APPROVAL_PENDING' AND biz_id = ?",
                Integer.class, expenseApproval);
        assertThat(after).isZero();
        // Transient SSE sync views must never be persisted into sys_notification.
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_notification WHERE type = 'APPROVAL_SYNC'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM fin_expense WHERE id = ?", String.class, Long.valueOf(expenseId)))
                .isEqualTo("DRAFT");
    }

    private Map<String, Object> validExpense(String tag) {
        return Map.of(
                "title", "细节回归_" + tag + "_" + System.nanoTime(),
                "expenseDate", YearMonth.now() + "-01",
                "items", List.of(Map.of("amount", 66.50, "category", "差旅")));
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
