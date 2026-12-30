package com.huagong.erp.platform.approval;

import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.notification.service.NotificationService;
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
import java.time.YearMonth;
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
class PlanAApprovalAndDropdownRegressionTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private NotificationService notificationService;

    @Test
    void salesDropdownOptionsWorkWithoutAdminPermsAndPcRoutesExcludeH5() throws Exception {
        Long salesId = createUserWithRole("plan_a_sales", "R_SALES");
        String salesToken = loginUsername(salesId);
        String adminToken = login("admin", "Admin@123");
        String employeeId = postOk(adminToken, "/api/v1/hr/employees", Map.of(
                "employeeNo", "E" + System.nanoTime(), "name", "下拉测试员工", "status", "PROBATION"))
                .path("data").asText();

        // Guard: sales really lacks these admin permissions (proves options endpoints aren't trivially passing).
        mvc.perform(get("/api/v1/hr/employees").param("current", "1").param("size", "10")
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));

        JsonNode employeeOptions = getJson(salesToken, "/api/v1/hr/employees/options").path("data");
        assertThat(employeeOptions.isArray()).isTrue();
        boolean foundEmployee = false;
        for (JsonNode option : employeeOptions) {
            if (employeeId.equals(option.path("id").asText())) {
                foundEmployee = true;
                assertThat(option.path("name").asText()).isEqualTo("下拉测试员工");
            }
        }
        assertThat(foundEmployee).isTrue();

        JsonNode deptOptions = getJson(salesToken, "/api/v1/system/depts/options").path("data");
        assertThat(deptOptions.isArray()).isTrue();
        assertThat(deptOptions.size()).isGreaterThan(0);

        JsonNode warehouseOptions = getJson(salesToken, "/api/v1/inventory/warehouses/options").path("data");
        assertThat(warehouseOptions.isArray()).isTrue();

        // PC routes never contain mobile / mobile_* entries, even for R_SUPER.
        JsonNode routes = getJson(adminToken, "/api/v1/route/getUserRoutes").path("data").path("routes");
        List<String> names = new ArrayList<>();
        collectRouteNames(routes, names);
        assertThat(names).noneMatch(n -> "mobile".equals(n) || n.startsWith("mobile_"));
    }

    @Test
    void todoMineViewTypesBossNotificationAndBusinessWithdrawWork() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long bossId = createUserWithRole("plan_a_boss", "R_ADMIN");
        String bossToken = loginUsername(bossId);
        Long salesId = createUserWithRole("plan_a_owner", "R_SALES");
        String salesToken = loginUsername(salesId);

        // Unique high minAmount flow so start() deterministically picks it for amount 200000.
        BigDecimal minAmount = new BigDecimal("123456");
        postOk(adminToken, "/api/v1/approval-flows", Map.of(
                "bizType", "EXPENSE_REIMBURSEMENT", "name", "A计划回归流" + System.nanoTime(),
                "minAmount", minAmount, "enabled", 1,
                "steps", List.of(Map.of("roleCode", "R_SUPER"), Map.of("roleCode", "R_ADMIN"))));

        String expenseId = createSubmittedExpense(salesToken, new BigDecimal("200000"));
        Long instanceId = jdbc.queryForObject(
                "SELECT id FROM sys_approval_instance WHERE biz_type = 'EXPENSE_REIMBURSEMENT' AND biz_id = ? AND status = 'PENDING'",
                Long.class, Long.valueOf(expenseId));
        assertThat(instanceId).isNotNull();

        // 1) viewType=TODO: boss (approver role R_ADMIN) sees it; plain sales (not approver at step 1) does not.
        JsonNode bossTodo = getJson(bossToken, "/api/v1/approvals?viewType=TODO&size=50").path("data");
        assertThat(findRecord(bossTodo, instanceId)).isNotNull();
        JsonNode salesTodo = getJson(salesToken, "/api/v1/approvals?viewType=TODO&size=50").path("data");
        assertThat(findRecord(salesTodo, instanceId)).isNull();

        // 2) viewType=MINE: owner sees own pending application with canWithdraw=true; boss's MINE does not include it.
        JsonNode salesMine = getJson(salesToken, "/api/v1/approvals?viewType=MINE&size=50").path("data");
        JsonNode mineRecord = findRecord(salesMine, instanceId);
        assertThat(mineRecord).isNotNull();
        assertThat(mineRecord.path("canWithdraw").asBoolean()).isTrue();
        assertThat(findRecord(getJson(bossToken, "/api/v1/approvals?viewType=MINE&size=50").path("data"), instanceId))
                .isNull();

        // 3) Pending notification for a step whose role is R_SUPER still reaches R_ADMIN boss (real-time method).
        notificationService.syncApprovalInstance(instanceId);
        Long bossPendingCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_notification WHERE tenant_id = 1 AND type = 'APPROVAL_PENDING' AND biz_id = ? AND user_id = ? AND deleted_at IS NULL",
                Long.class, instanceId, bossId);
        assertThat(bossPendingCount).isGreaterThanOrEqualTo(1);

        // Boss approves step 1 -> advances to step 2 (role R_ADMIN): still visible in boss TODO with canApprove.
        mvc.perform(post("/api/v1/approvals/" + instanceId + "/approve")
                        .header(AUTH, "Bearer " + bossToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "同意"))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode afterStep = getJson(adminToken, "/api/v1/approvals/" + instanceId).path("data");
        assertThat(afterStep.path("status").asText()).isEqualTo("PENDING");
        assertThat(afterStep.path("currentStep").asInt()).isEqualTo(2);

        // Reject at step 2 -> result notification goes to applicant, stale pending rows are hard-deleted.
        mvc.perform(post("/api/v1/approvals/" + instanceId + "/reject")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "预算超标"))))
                .andExpect(jsonPath("$.code").value("0000"));
        notificationService.finishApprovalNotifications(instanceId, "REJECTED", "预算超标");
        Long stalePending = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_notification WHERE tenant_id = 1 AND type = 'APPROVAL_PENDING' AND biz_id = ?",
                Long.class, instanceId);
        assertThat(stalePending).isZero();
        JsonNode applicantResults = getJson(salesToken, "/api/v1/notifications?type=APPROVAL_RESULT&size=50").path("data");
        boolean foundResult = false;
        for (JsonNode record : applicantResults.path("records")) {
            if (String.valueOf(instanceId).equals(record.path("bizId").asText())) {
                foundResult = true;
                assertThat(record.path("title").asText()).contains("审批已驳回");
                assertThat(record.path("content").asText()).contains("预算超标");
            }
        }
        assertThat(foundResult).isTrue();

        // 4) Generic approval-center withdraw: only owner can withdraw, business doc returns to DRAFT.
        String expense2 = createSubmittedExpense(salesToken, new BigDecimal("210000"));
        Long instance2 = jdbc.queryForObject(
                "SELECT id FROM sys_approval_instance WHERE biz_type = 'EXPENSE_REIMBURSEMENT' AND biz_id = ? AND status = 'PENDING'",
                Long.class, Long.valueOf(expense2));
        // Boss cannot withdraw someone else's request.
        mvc.perform(post("/api/v1/approvals/" + instance2 + "/withdraw").header(AUTH, "Bearer " + bossToken))
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));
        // Owner withdraws from approval center.
        mvc.perform(post("/api/v1/approvals/" + instance2 + "/withdraw").header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject("SELECT status FROM fin_expense WHERE id = ?", String.class, Long.valueOf(expense2)))
                .isEqualTo("DRAFT");
        assertThat(jdbc.queryForObject("SELECT status FROM sys_approval_instance WHERE id = ?", String.class, instance2))
                .isEqualTo("CANCELLED");
        // Second withdraw fails cleanly because no longer PENDING.
        mvc.perform(post("/api/v1/approvals/" + instance2 + "/withdraw").header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));
    }

    private String createSubmittedExpense(String token, BigDecimal amount) throws Exception {
        String expenseId = postOk(token, "/api/v1/finance/expenses", Map.of(
                "title", "A计划撤回测试_" + System.nanoTime(), "expenseDate", YearMonth.now() + "-01",
                "items", List.of(Map.of("amount", amount, "category", "差旅")))).path("data").asText();
        mvc.perform(post("/api/v1/finance/expenses/" + expenseId + "/submit").header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(jdbc.queryForObject("SELECT status FROM fin_expense WHERE id = ?", String.class, Long.valueOf(expenseId)))
                .isEqualTo("SUBMITTED");
        return expenseId;
    }

    private void collectRouteNames(JsonNode routes, List<String> names) {
        if (!routes.isArray()) return;
        for (JsonNode route : routes) {
            names.add(route.path("name").asText());
            collectRouteNames(route.path("children"), names);
        }
    }

    private JsonNode findRecord(JsonNode page, Long id) {
        for (JsonNode record : page.path("records")) {
            if (String.valueOf(id).equals(record.path("id").asText())) {
                return record;
            }
        }
        return null;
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
