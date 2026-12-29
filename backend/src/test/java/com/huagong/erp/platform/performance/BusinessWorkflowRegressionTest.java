package com.huagong.erp.platform.performance;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceDay;
import com.huagong.erp.platform.performance.attendance.service.AttendanceAggregateService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceDayService;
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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end regression tests for normal daily workflows with the approval
 * engine enabled (default test properties disable approvals).
 */
@SpringBootTest(properties = {
        "app.approval.enabled=true",
        "app.approval.callback-token=test-callback-token"
})
@AutoConfigureMockMvc
@Transactional
class BusinessWorkflowRegressionTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private AttendanceAggregateService aggregateService;
    @Autowired
    private AttendanceDayService dayService;

    @Test
    void leaveAndMakeupSubmitGoToBossApprovalInsteadOfAutoApprove() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long salesUserId = createSalesUser("sales_flow");
        String salesToken = loginUsername(salesUserId);

        // 1) Leave must stay PENDING with an approval instance until boss approves.
        LocalDate leaveDay = LocalDate.now().plusDays(360)
                .with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));
        String leaveResp = mvc.perform(post("/api/v1/hr/leave/requests")
                        .header(AUTH, "Bearer " + salesToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeId", 3, "startDate", leaveDay.toString(),
                                "endDate", leaveDay.toString(), "reason", "家里有事需要请假"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String leaveId = objectMapper.readTree(leaveResp).path("data").path("id").asText();

        Long leaveInstance = pendingInstance("LEAVE_REQUEST", leaveId);
        assertThat(leaveInstance).as("leave approval instance must exist").isNotNull();

        // Boss approves via approval center -> leave becomes APPROVED.
        approve(adminToken, leaveInstance);
        String leaveStatus = jdbc.queryForObject(
                "SELECT status FROM hr_leave_request WHERE id = ?", String.class, Long.valueOf(leaveId));
        assertThat(leaveStatus).isEqualTo("APPROVED");

        // 2) Makeup must NOT write clock records before approval.
        LocalDate makeupDate = LocalDate.now().minusDays(20)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.TUESDAY));
        String applyResp = mvc.perform(post("/api/v1/hr/attendance/applies")
                        .header(AUTH, "Bearer " + salesToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "applyType", "MAKEUP", "applyDate", makeupDate.toString(),
                                "startTime", makeupDate + "T09:00:00", "slotNo", 1, "clockType", "IN",
                                "reason", "早上忘记打卡需要补卡"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String applyId = objectMapper.readTree(applyResp).path("data").path("id").asText();

        Long clocksBefore = jdbc.queryForObject("""
                SELECT COUNT(*) FROM hr_attendance_clock
                WHERE user_id = ? AND work_date = ? AND clock_type = 'IN' AND slot_no = 1 AND deleted_at IS NULL
                """, Long.class, salesUserId, makeupDate);
        assertThat(clocksBefore).isZero();

        approve(adminToken, pendingInstance("ATTENDANCE_APPLY", applyId));

        Long clocksAfter = jdbc.queryForObject("""
                SELECT COUNT(*) FROM hr_attendance_clock
                WHERE user_id = ? AND work_date = ? AND clock_type = 'IN' AND slot_no = 1
                  AND method = 'MAKEUP' AND deleted_at IS NULL
                """, Long.class, salesUserId, makeupDate);
        assertThat(clocksAfter).isEqualTo(1L);
    }

    @Test
    void payrollEffectiveAttendanceBackfillsMissingPunchDaysWithoutCountingWeekends() {
        Long userId = createSalesUser("sales_pay");
        YearMonth month = YearMonth.of(2026, 11);
        // Only punched on two workdays; every other workday has zero punches.
        LocalDate d1 = LocalDate.of(2026, 11, 2); // Monday
        LocalDate d2 = LocalDate.of(2026, 11, 3); // Tuesday
        insertClock(userId, d1, LocalDateTime.of(d1, java.time.LocalTime.of(9, 0)));
        insertClock(userId, d2, LocalDateTime.of(d2, java.time.LocalTime.of(9, 0)));

        var attendance = aggregateService.effectiveAttendance("2026-11", userId);

        assertThat(attendance).isNotNull();
        int fullWorkdays = dayService.fullMonthWorkdays(userId, month);
        assertThat(fullWorkdays).isGreaterThan(15);
        assertThat(attendance.getStandardDays()).isEqualByComparingTo(BigDecimal.valueOf(fullWorkdays));
        // Unworked weekdays backfilled and counted as absent, weekends NOT counted.
        assertThat(attendance.getAbsentDays())
                .isEqualByComparingTo(BigDecimal.valueOf(fullWorkdays - 2L));
        assertThat(attendance.getAttendanceDays()).isEqualByComparingTo("2.00");

        HrAttendanceDay saturday = dayService.calculate(userId, LocalDate.of(2026, 11, 7), true);
        assertThat(saturday.getDayType()).isEqualTo(HrAttendanceDay.TYPE_REST);
        assertThat(saturday.getStatus()).isEqualTo(HrAttendanceDay.STATUS_NORMAL);
        assertThat(saturday.getAbsentMinutes()).isZero();
    }

    @Test
    void workLogDoesNotLeakCompanyWideReceiptsToSalesRole() throws Exception {
        Long salesUserId = createSalesUser("sales_scope");
        String salesToken = loginUsername(salesUserId);
        LocalDate day = LocalDate.of(2027, 5, 20);

        jdbc.update("""
                INSERT INTO sal_receipt_record
                (id, tenant_id, plan_id, amount, received_by, employee_dept_id, received_at, receive_date)
                VALUES (?, 1, ?, 8888.00, 1000, 100, ?, ?)
                """, uniqueId(), uniqueId(), Timestamp.valueOf(day.atTime(10, 30)), day);

        JsonNode salesView = getJson(salesToken, "/api/v1/crm/work-logs?date=" + day + "&current=1&size=50");
        assertThat(salesView.path("data").path("summary").path("receiptCount").asInt()).isZero();
        for (JsonNode emp : salesView.path("data").path("employees")) {
            assertThat(emp.path("ownerId").asText()).isNotEqualTo("1000");
        }

        // Boss with ALL scope still sees the company receipt.
        String adminToken = login("admin", "Admin@123");
        JsonNode bossView = getJson(adminToken, "/api/v1/crm/work-logs?date=" + day + "&current=1&size=50");
        assertThat(bossView.path("data").path("summary").path("receiptCount").asInt()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void makeupAdminApprovalUpdatesExistingClockAndExposesPayload() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long salesUserId = createSalesUser("sales_fix");
        String salesToken = loginUsername(salesUserId);

        LocalDate date = LocalDate.now().minusDays(35)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.THURSDAY));
        insertClock(salesUserId, date, LocalDateTime.of(date, java.time.LocalTime.of(9, 45)));
        insertOutClock(salesUserId, date, LocalDateTime.of(date, java.time.LocalTime.of(18, 0)));

        String applyBody = mvc.perform(post("/api/v1/hr/attendance/applies")
                        .header(AUTH, "Bearer " + salesToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "applyType", "MAKEUP", "applyDate", date.toString(),
                                "startTime", date + "T09:05:00", "slotNo", 1, "clockType", "IN",
                                "reason", "前台打卡机故障核实补卡"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String applyId = objectMapper.readTree(applyBody).path("data").path("id").asText();
        Long instanceId = pendingInstance("ATTENDANCE_APPLY", applyId);

        JsonNode detail = getJson(adminToken, "/api/v1/approvals/" + instanceId).path("data");
        assertThat(detail.path("payload").asText()).contains("补卡时间").contains("申请理由");
        assertThat(detail.path("title").asText()).contains("上班卡");

        // Admin attendance page list marks this row as approvable for boss.
        JsonNode adminList = getJson(adminToken,
                "/api/v1/hr/attendance/applies?applyType=MAKEUP&status=PENDING&size=50").path("data").path("records");
        boolean foundCanApprove = false;
        for (JsonNode row : adminList) {
            if (applyId.equals(row.path("id").asText()) && row.path("canApprove").asBoolean()) {
                foundCanApprove = true;
            }
        }
        assertThat(foundCanApprove).isTrue();

        // Approve from the attendance admin page endpoint.
        mvc.perform(post("/api/v1/hr/attendance/applies/" + applyId + "/approve")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "核实通过"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        List<String> times = jdbc.queryForList("""
                SELECT DATE_FORMAT(clock_time, '%H:%i') FROM hr_attendance_clock
                WHERE user_id = ? AND work_date = ? AND clock_type = 'IN' AND slot_no = 1 AND deleted_at IS NULL
                """, String.class, salesUserId, date);
        assertThat(times).containsExactly("09:05");
        String dayStatus = jdbc.queryForObject(
                "SELECT status FROM hr_attendance_day WHERE user_id = ? AND work_date = ? AND deleted_at IS NULL",
                String.class, salesUserId, date);
        assertThat(dayStatus).isEqualTo("NORMAL");
    }

    @Test
    void adminAdjustDayStatusSurvivesRecalculateAndPayrollAggregation() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long userId = createSalesUser("sales_adj");
        LocalDate date = LocalDate.of(2026, 11, 10); // Tuesday
        insertClock(userId, date, LocalDateTime.of(date, java.time.LocalTime.of(10, 30)));
        insertOutClock(userId, date, LocalDateTime.of(date, java.time.LocalTime.of(18, 0)));

        dayService.recalculateMonth(userId, "2026-11");
        String before = jdbc.queryForObject(
                "SELECT status FROM hr_attendance_day WHERE user_id = ? AND work_date = ? AND deleted_at IS NULL",
                String.class, userId, date);
        assertThat(before).isEqualTo("LATE");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/hr/attendance/days/adjust")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId, "workDate", date.toString(),
                                "action", "NORMAL", "reason", "外出拜访客户已由老板确认"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        // Even payroll generation backfill + manual recalculate must keep the manual override.
        dayService.recalculateMonth(userId, "2026-11");
        var eff = aggregateService.effectiveAttendance("2026-11", userId);
        assertThat(eff).isNotNull();
        assertThat(eff.getLateCount()).isEqualTo(0);
        assertThat(eff.getLateMinutes()).isEqualTo(0);

        Integer manualFlag = jdbc.queryForObject(
                "SELECT manual_override FROM hr_attendance_day WHERE user_id = ? AND work_date = ? AND deleted_at IS NULL",
                Integer.class, userId, date);
        assertThat(manualFlag).isEqualTo(1);

        // Reset restores automatic settlement from the 10:30 clock -> late again.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/hr/attendance/days/adjust")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId, "workDate", date.toString(),
                                "action", "RESET", "reason", "核实后仍需按迟到处理"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
        String afterReset = jdbc.queryForObject(
                "SELECT status FROM hr_attendance_day WHERE user_id = ? AND work_date = ? AND deleted_at IS NULL",
                String.class, userId, date);
        assertThat(afterReset).isEqualTo("LATE");
    }

    private void approve(String adminToken, Long instanceId) throws Exception {
        mvc.perform(post("/api/v1/approvals/" + instanceId + "/approve")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "同意"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private Long pendingInstance(String bizType, String bizId) {
        List<Long> ids = jdbc.queryForList("""
                SELECT id FROM sys_approval_instance
                WHERE tenant_id = 1 AND biz_type = ? AND biz_id = ? AND status = 'PENDING' AND deleted_at IS NULL
                ORDER BY id DESC LIMIT 1
                """, Long.class, bizType, Long.valueOf(bizId));
        return ids.isEmpty() ? null : ids.get(0);
    }

    private Long createSalesUser(String prefix) {
        long id = uniqueId();
        String username = prefix + "_" + String.valueOf(id).substring(String.valueOf(id).length() - 8);
        String adminHash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = 1000", String.class);
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, dept_id, status, must_change_password)
                VALUES (?, 1, ?, ?, ?, 101, 1, 0)
                """, id, username, adminHash, prefix + "测试");
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE tenant_id = 1 AND code = 'R_SALES' LIMIT 1", Long.class);
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)", id, roleId);
        return id;
    }

    private String loginUsername(Long userId) throws Exception {
        String username = jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, userId);
        return login(username, "Admin@123");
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

    private JsonNode getJson(String token, String url) throws Exception {
        String body = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private void insertClock(Long userId, LocalDate workDate, LocalDateTime time) {
        jdbc.update("""
                INSERT INTO hr_attendance_clock
                (id, tenant_id, user_id, work_date, clock_type, slot_no, clock_time, method, source, status, group_id, shift_id)
                VALUES (?, 1, ?, ?, 'IN', 1, ?, 'COMPANY', 'WIFI', 'NORMAL', 1, 1)
                """, uniqueId(), userId, workDate, Timestamp.valueOf(time));
    }

    private void insertOutClock(Long userId, LocalDate workDate, LocalDateTime time) {
        jdbc.update("""
                INSERT INTO hr_attendance_clock
                (id, tenant_id, user_id, work_date, clock_type, slot_no, clock_time, method, source, status, group_id, shift_id)
                VALUES (?, 1, ?, ?, 'OUT', 1, ?, 'COMPANY', 'WIFI', 'NORMAL', 1, 1)
                """, uniqueId(), userId, workDate, Timestamp.valueOf(time));
    }

    private static long uniqueId() {
        return (System.currentTimeMillis() % 1_000_000_000L) * 1_000_000L
                + java.util.concurrent.ThreadLocalRandom.current().nextInt(1_000_000);
    }
}
