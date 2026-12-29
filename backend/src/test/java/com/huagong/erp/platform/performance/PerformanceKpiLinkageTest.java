package com.huagong.erp.platform.performance;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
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
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.approval.enabled=true",
        "app.approval.callback-token=test-callback-token"
})
@AutoConfigureMockMvc
@Transactional
class PerformanceKpiLinkageTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void achievementCountsOnlyActiveContractsAndCreditsOwnerForReceipt() throws Exception {
        String adminToken = login("admin", "Admin@123");
        YearMonth ym = YearMonth.now();
        String period = ym.toString();

        // Sales user with R_SALES role and HR employee record + performance base salary.
        long[] sales = createUserWithEmployee("kpi_sales", "R_SALES");
        long salesUserId = sales[0];
        long salesEmpId = sales[1];
        postForId(adminToken, "/api/v1/performance/salary-configs", Map.of(
                "userId", salesUserId, "baseSalary", new BigDecimal("5000"),
                "performanceBase", new BigDecimal("2000"), "status", 1));

        Long customerId = insertCustomer();
        LocalDate today = LocalDate.now();
        // Active contract 100,000 + draft contract 500,000 -> only 100,000 counts.
        insertContract("ACT" + suffix(), customerId, salesUserId, salesEmpId, "ACTIVE", "100000", today);
        insertContract("DFT" + suffix(), customerId, salesUserId, salesEmpId, "DRAFT", "500000", today);

        // Receipt of 50,000 entered by admin (1000) on a payment plan belonging to sales contract -> owner gets credit.
        Long planId = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 1 FROM sal_payment_plan", Long.class);
        jdbc.update("""
                INSERT INTO sal_payment_plan
                (id, tenant_id, contract_id, customer_id, seq, amount, received_amount, status, source_type, plan_date)
                VALUES (?, 1, ?, ?, 1, 100000, 0, 'PARTIAL', 'CONTRACT', ?)
                """, planId, contractIdByOwner(salesUserId), customerId, today);
        jdbc.update("""
                INSERT INTO sal_receipt_record
                (id, tenant_id, plan_id, contract_id, customer_id, amount, received_by, received_at, receive_date)
                VALUES (?, 1, ?, ?, ?, 50000, 1000, ?, ?)
                """, id(), planId, contractIdByOwner(salesUserId), customerId, Timestamp.valueOf(LocalDateTime.now()), today);

        // Non-sales employee with R_STOCK role must skip sales_only metrics.
        long[] stock = createUserWithEmployee("kpi_stock", "R_STOCK");

        mvc.perform(post("/api/v1/performance/kpi/generate").param("period", period).header(AUTH, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode salesSummary = getJson(adminToken,
                "/api/v1/performance/kpi/summary/" + salesEmpId + "?period=" + period).path("data");
        BigDecimal contractActual = metricActual(salesSummary, "CONTRACT_AMOUNT");
        BigDecimal receiptActual = metricActual(salesSummary, "RECEIPT_AMOUNT");
        assertThat(contractActual).isEqualByComparingTo("100000");
        assertThat(receiptActual).isEqualByComparingTo("50000");

        JsonNode stockSummary = getJson(adminToken,
                "/api/v1/performance/kpi/summary/" + stock[1] + "?period=" + period).path("data");
        for (JsonNode s : stockSummary.path("scores")) {
            assertThat(s.path("metricCode").asText()).isNotIn("CONTRACT_AMOUNT", "CONTRACT_COUNT", "RECEIPT_AMOUNT", "COMMISSION_AMOUNT");
        }

        // Sales employee can view own KPI via /my and only sees own row in /summaries.
        String salesToken = login(jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, salesUserId), "Admin@123");
        JsonNode mine = getJson(salesToken, "/api/v1/performance/kpi/my?period=" + period).path("data");
        assertThat(mine.path("employeeId").asText()).isEqualTo(String.valueOf(salesEmpId));
        JsonNode salesList = getJson(salesToken, "/api/v1/performance/kpi/summaries?period=" + period).path("data");
        for (JsonNode r : salesList) {
            assertThat(r.path("employeeId").asText()).isEqualTo(String.valueOf(salesEmpId));
        }

        // Confirm & lock -> generate payroll includes performance pay; re-running generate must not unlock.
        postOk(adminToken, "/api/v1/performance/kpi/summary/" + salesEmpId + "/confirm?period=" + period);
        postOk(adminToken, "/api/v1/performance/kpi/summary/" + salesEmpId + "/lock?period=" + period);
        BigDecimal lockedAmount = getJson(adminToken,
                "/api/v1/performance/kpi/summary/" + salesEmpId + "?period=" + period)
                .path("data").path("performanceAmount").decimalValue();
        assertThat(lockedAmount).isPositive();

        mvc.perform(post("/api/v1/performance/kpi/generate").param("period", period).header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode afterRegen = getJson(adminToken,
                "/api/v1/performance/kpi/summary/" + salesEmpId + "?period=" + period).path("data");
        assertThat(afterRegen.path("status").asText()).isEqualTo("LOCKED");
        assertThat(afterRegen.path("performanceAmount").decimalValue()).isEqualByComparingTo(lockedAmount);

        mvc.perform(post("/api/v1/performance/payrolls/generate").header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("period", period))))
                .andExpect(jsonPath("$.code").value("0000"));
        BigDecimal payrollPerf = jdbc.queryForObject("""
                SELECT performance_amount FROM hr_payroll
                WHERE tenant_id = 1 AND user_id = ? AND period = ? AND deleted_at IS NULL
                ORDER BY id DESC LIMIT 1
                """, BigDecimal.class, salesUserId, period);
        assertThat(payrollPerf).isEqualByComparingTo(lockedAmount);
    }

    @Test
    void submitApprovalWorksWithDefaultPerformanceFlow() throws Exception {
        String adminToken = login("admin", "Admin@123");
        long[] sales = createUserWithEmployee("kpi_flow", "R_SALES");
        postForId(adminToken, "/api/v1/performance/salary-configs", Map.of(
                "userId", sales[0], "baseSalary", new BigDecimal("5000"),
                "performanceBase", new BigDecimal("1000"), "status", 1));
        String period = YearMonth.now().toString();
        mvc.perform(post("/api/v1/performance/kpi/generate").param("period", period).header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));

        postOk(adminToken, "/api/v1/performance/kpi/summary/" + sales[1] + "/submit-approval?period=" + period);
        String status = jdbc.queryForObject(
                "SELECT status FROM hr_performance_summary WHERE employee_id = ? AND period = ? AND tenant_id = 1",
                String.class, sales[1], period);
        assertThat(status).isEqualTo("PENDING_APPROVAL");

        // Admin approve PERFORMANCE instance -> summary becomes CONFIRMED.
        List<Long> inst = jdbc.queryForList("""
                SELECT i.id FROM sys_approval_instance i
                JOIN hr_performance_summary s ON s.id = i.biz_id AND i.biz_type = 'PERFORMANCE'
                WHERE s.employee_id = ? AND s.period = ? AND i.status = 'PENDING' AND i.deleted_at IS NULL
                ORDER BY i.id DESC LIMIT 1
                """, Long.class, sales[1], period);
        assertThat(inst).isNotEmpty();
        mvc.perform(post("/api/v1/approvals/" + inst.get(0) + "/approve")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "同意"))))
                .andExpect(jsonPath("$.code").value("0000"));
        String after = jdbc.queryForObject(
                "SELECT status FROM hr_performance_summary WHERE employee_id = ? AND period = ? AND tenant_id = 1",
                String.class, sales[1], period);
        assertThat(after).isEqualTo("CONFIRMED");
    }

    private BigDecimal metricActual(JsonNode summary, String code) {
        for (JsonNode s : summary.path("scores")) {
            if (code.equals(s.path("metricCode").asText())) {
                return s.path("actualValue").decimalValue();
            }
        }
        throw new AssertionError("metric not found: " + code);
    }

    private long[] createUserWithEmployee(String prefix, String roleCode) {
        long userId = id();
        String username = prefix + "_" + String.valueOf(userId).substring(String.valueOf(userId).length() - 8);
        String hash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = 1000", String.class);
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, dept_id, status, must_change_password)
                VALUES (?, 1, ?, ?, ?, 101, 1, 0)
                """, userId, username, hash, prefix);
        Long roleId = jdbc.queryForObject("SELECT id FROM sys_role WHERE tenant_id = 1 AND code = ? LIMIT 1", Long.class, roleCode);
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)", userId, roleId);
        long empId = id() + 1;
        jdbc.update("""
                INSERT INTO hr_employee (id, tenant_id, employee_no, name, user_id, status, hire_date)
                VALUES (?, 1, ?, ?, ?, 'ACTIVE', ?)
                """, empId, "E" + String.valueOf(empId).substring(String.valueOf(empId).length() - 8), username, userId, LocalDate.now().minusYears(1));
        return new long[]{userId, empId};
    }

    private Long insertCustomer() {
        long cid = id();
        jdbc.update("INSERT INTO crm_customer (id, tenant_id, code, name, type, pool_status, status) VALUES (?, 1, ?, ?, 'COMPANY', 'OWNED', 1)",
                cid, "C" + suffix(), "KPI测试客户" + suffix());
        return cid;
    }

    private void insertContract(String code, Long customerId, long ownerId, long empId, String status, String amount, LocalDate signDate) {
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title, status, total_amount, sign_date, owner_id, employee_id)
                VALUES (?, 1, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id(), code, customerId, "绩效测试合同" + code, status, new BigDecimal(amount), signDate, ownerId, empId);
    }

    private Long contractIdByOwner(long ownerId) {
        return jdbc.queryForObject("SELECT id FROM sal_contract WHERE tenant_id = 1 AND owner_id = ? AND status = 'ACTIVE' ORDER BY id LIMIT 1", Long.class, ownerId);
    }

    private String postForId(String token, String url, Object body) throws Exception {
        String resp = mvc.perform(post(url).header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(resp).path("data").asText();
    }

    private void postOk(String token, String url) throws Exception {
        mvc.perform(post(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode getJson(String token, String url) throws Exception {
        String body = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private static long id() {
        return (System.currentTimeMillis() % 100_000_000L) * 100_000L
                + ThreadLocalRandom.current().nextInt(100_000);
    }

    private static String suffix() {
        return UUIDish.random();
    }

    private static class UUIDish {
        static String random() {
            return java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        }
    }
}
