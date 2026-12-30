package com.huagong.erp.platform.performance.kpi.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.service.AttendanceGroupService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceReportService;
import com.huagong.erp.platform.performance.kpi.dto.PerformanceTargetRequest;
import com.huagong.erp.platform.performance.kpi.dto.PerformanceTargetView;
import com.huagong.erp.platform.performance.kpi.dto.PerformanceMetricRequest;
import com.huagong.erp.platform.performance.kpi.dto.PerformanceMetricView;
import com.huagong.erp.platform.performance.kpi.dto.PerformanceScoreView;
import com.huagong.erp.platform.performance.kpi.dto.PerformanceSummaryView;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PerformanceKpiService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    private final JdbcTemplate jdbc;
    private final ApprovalService approvalService;
    private final AttendanceReportService attendanceReportService;
    private final AttendanceGroupService attendanceGroupService;
    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    public List<PerformanceMetricView> metrics() {
        long tenantId = TenantContext.getOrDefault();
        return jdbc.query("""
                SELECT id, code, name, data_source, unit, weight, default_target, direction, status, remark, sales_only
                FROM hr_performance_metric
                WHERE tenant_id = ? AND deleted_at IS NULL
                ORDER BY id
                """, (rs, rowNum) -> new PerformanceMetricView(
                rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("data_source"), rs.getString("unit"),
                rs.getBigDecimal("weight"), rs.getBigDecimal("default_target"),
                rs.getString("direction"), rs.getInt("status"), rs.getString("remark"),
                rs.getInt("sales_only") == 1), tenantId);
    }

    @Transactional
    public void updateMetric(Long id, PerformanceMetricRequest request) {
        long tenantId = TenantContext.getOrDefault();
        int updated = jdbc.update("""
                UPDATE hr_performance_metric
                SET weight = ?, default_target = ?, direction = ?, status = ?, remark = ?
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """,
                request.weight() == null ? BigDecimal.ZERO : request.weight(),
                request.defaultTarget() == null ? BigDecimal.ZERO : request.defaultTarget(),
                StringUtils.hasText(request.direction()) ? request.direction() : "HIGHER_BETTER",
                request.status() == null ? 1 : request.status(),
                request.remark(), tenantId, id);
        if (updated == 0) {
            throw BizException.notFound("绩效指标不存在");
        }
    }

    @Transactional
    public int generate(String period) {
        if (!StringUtils.hasText(period) || !period.matches("\\d{4}-\\d{2}")) {
            throw BizException.badRequest("考核周期格式应为 yyyy-MM");
        }
        YearMonth month = YearMonth.of(Integer.parseInt(period.substring(0, 4)), Integer.parseInt(period.substring(5)));
        long tenantId = TenantContext.getOrDefault();
        List<MetricRow> metrics = jdbc.query("""
                SELECT * FROM hr_performance_metric
                WHERE tenant_id = ? AND status = 1 AND deleted_at IS NULL ORDER BY id
                """, (rs, rowNum) -> new MetricRow(
                rs.getString("code"), rs.getString("name"), rs.getString("data_source"),
                rs.getBigDecimal("weight"), rs.getBigDecimal("default_target"),
                rs.getString("direction"), rs.getInt("sales_only") == 1), tenantId);
        if (metrics.isEmpty()) {
            throw BizException.badRequest("请先配置绩效指标");
        }
        BigDecimal globalWeight = metrics.stream().map(MetricRow::weight)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (globalWeight.signum() <= 0) {
            throw BizException.badRequest("绩效指标权重不能全部为 0");
        }

        List<EmployeeRow> employees = jdbc.query("""
                SELECT id, employee_no, name, dept_id, user_id
                FROM hr_employee
                WHERE tenant_id = ? AND deleted_at IS NULL AND status IN ('ACTIVE', 'PROBATION')
                ORDER BY id
                """, (rs, rowNum) -> new EmployeeRow(
                rs.getLong("id"), rs.getString("employee_no"), rs.getString("name"),
                rs.getObject("dept_id") == null ? null : rs.getLong("dept_id"),
                rs.getObject("user_id") == null ? null : rs.getLong("user_id")), tenantId);

        int changed = 0;
        for (EmployeeRow employee : employees) {
            List<String> statusRows = jdbc.queryForList("""
                    SELECT status FROM hr_performance_summary
                    WHERE tenant_id = ? AND employee_id = ? AND period = ? AND deleted_at IS NULL
                    """, String.class, tenantId, employee.id(), period);
            if (!statusRows.isEmpty()
                    && ("LOCKED".equals(statusRows.get(0)) || "PENDING_APPROVAL".equals(statusRows.get(0)))) {
                // 已锁定或审批中的绩效不能被重算覆盖，否则工资单取数会被清空。
                continue;
            }
            List<MetricRow> applicable = metrics.stream()
                    .filter(m -> !m.salesOnly() || isSalesEligible(employee, tenantId, period))
                    .toList();
            if (applicable.isEmpty()) {
                applicable = metrics;
            }
            BigDecimal weightTotal = applicable.stream().map(MetricRow::weight)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (weightTotal.signum() <= 0) {
                continue;
            }
            AttendanceReportService.MonthlyStat attendance = employee.userId() == null
                    ? null : attendanceReportService.monthlyStat(employee.userId(), month);
            List<PerformanceScoreView> scores = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            java.util.Map<String, BigDecimal> overrides = new java.util.HashMap<>();
            jdbc.query("""
                    SELECT metric_code, target_value FROM hr_performance_target
                    WHERE tenant_id = ? AND employee_id = ? AND period = ? AND deleted_at IS NULL
                    """, rs -> {
                overrides.put(rs.getString("metric_code"), rs.getBigDecimal("target_value"));
            }, tenantId, employee.id(), period);
            for (MetricRow metric : applicable) {
                BigDecimal actual = actual(metric.dataSource(), tenantId, employee, period, attendance);
                BigDecimal target = overrides.getOrDefault(metric.code(),
                        metric.defaultTarget() == null ? BigDecimal.ZERO : metric.defaultTarget());
                BigDecimal score = score(actual, target, metric.direction());
                BigDecimal weighted = score.multiply(metric.weight())
                        .divide(weightTotal, 2, RoundingMode.HALF_UP);
                total = total.add(weighted);
                scores.add(new PerformanceScoreView(metric.code(), metric.name(), actual, target,
                        score, metric.weight(), weighted));
            }
            total = total.setScale(2, RoundingMode.HALF_UP);
            BigDecimal coefficient = total.divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
                    .max(new BigDecimal("0.50")).min(new BigDecimal("1.50"));
            String grade = total.compareTo(new BigDecimal("110")) >= 0 ? "A"
                    : total.compareTo(new BigDecimal("90")) >= 0 ? "B"
                    : total.compareTo(new BigDecimal("70")) >= 0 ? "C" : "D";
            BigDecimal performanceBase = BigDecimal.ZERO;
            if (employee.userId() != null) {
                try {
                    performanceBase = jdbc.queryForObject("""
                            SELECT COALESCE(performance_base, 0) FROM hr_salary_config
                            WHERE tenant_id = ? AND user_id = ? AND deleted_at IS NULL
                            ORDER BY id DESC LIMIT 1
                            """, BigDecimal.class, tenantId, employee.userId());
                } catch (org.springframework.dao.EmptyResultDataAccessException ignored) {
                    performanceBase = BigDecimal.ZERO;
                }
            }
            BigDecimal performanceAmount = performanceBase.multiply(coefficient)
                    .setScale(2, RoundingMode.HALF_UP);

            jdbc.update("""
                    DELETE FROM hr_performance_score
                    WHERE tenant_id = ? AND employee_id = ? AND period = ?
                    """, tenantId, employee.id(), period);
            for (PerformanceScoreView score : scores) {
                jdbc.update("""
                        INSERT INTO hr_performance_score
                        (id, tenant_id, employee_id, period, metric_code, metric_name,
                         actual_value, target_value, score, weight, weighted_score)
                        VALUES (?,?,?,?,?,?,?,?,?,?,?)
                        """, IdWorker.getId(), tenantId, employee.id(), period,
                        score.metricCode(), score.metricName(), score.actualValue(),
                        score.targetValue(), score.score(), score.weight(), score.weightedScore());
            }

            jdbc.update("""
                    INSERT INTO hr_performance_summary
                    (id, tenant_id, employee_id, employee_no, employee_name, dept_id, period,
                     total_score, grade, coefficient, performance_base, performance_amount, status)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?, 'CALCULATED')
                    ON DUPLICATE KEY UPDATE
                      employee_no = VALUES(employee_no),
                      employee_name = VALUES(employee_name),
                      dept_id = VALUES(dept_id),
                      total_score = VALUES(total_score),
                      grade = VALUES(grade),
                      coefficient = VALUES(coefficient),
                      performance_base = VALUES(performance_base),
                      performance_amount = VALUES(performance_amount),
                      status = 'CALCULATED',
                      confirmed_at = NULL,
                      confirmed_by = NULL,
                      locked_at = NULL,
                      locked_by = NULL
                    """, IdWorker.getId(), tenantId, employee.id(), employee.employeeNo(),
                    employee.name(), employee.deptId(), period, total, grade, coefficient,
                    performanceBase, performanceAmount);
            changed++;
        }
        return changed;
    }

    public List<PerformanceSummaryView> summaries(String period) {
        long tenantId = TenantContext.getOrDefault();
        String scope = dataScopeService.conditionSql("s.dept_id", "e.user_id");
        String sql = "SELECT s.*, d.name AS dept_name FROM hr_performance_summary s"
                + " LEFT JOIN sys_dept d ON d.tenant_id = s.tenant_id AND d.id = s.dept_id AND d.deleted_at IS NULL"
                + " LEFT JOIN hr_employee e ON e.id = s.employee_id AND e.tenant_id = s.tenant_id AND e.deleted_at IS NULL"
                + " WHERE s.tenant_id = ? AND s.period = ? AND s.deleted_at IS NULL"
                + (scope != null ? " AND (" + scope + ")" : "")
                + " ORDER BY s.total_score DESC, s.employee_id";
        return jdbc.query(sql, (rs, rowNum) -> new PerformanceSummaryView(
                rs.getLong("employee_id"), rs.getString("employee_no"),
                rs.getString("employee_name"), rs.getString("dept_name"),
                rs.getString("period"), rs.getBigDecimal("total_score"),
                rs.getString("grade"), rs.getBigDecimal("coefficient"),
                rs.getBigDecimal("performance_base"), rs.getBigDecimal("performance_amount"),
                rs.getString("status"), List.of()), tenantId, period);
    }

    public PerformanceSummaryView summary(Long employeeId, String period) {
        PerformanceSummaryView row = doSummary(employeeId, period, true);
        if (row == null) {
            throw BizException.notFound("该员工本期绩效未生成");
        }
        return row;
    }

    /** Employee self-service: only returns the caller's own KPI summary, or null if not generated. */
    public PerformanceSummaryView mySummary(String period) {
        LoginUserSelf user = currentUserRef();
        if (user == null) {
            return null;
        }
        String p = StringUtils.hasText(period) ? period : YearMonth.now().toString();
        List<Long> employeeIds = jdbc.queryForList("""
                SELECT id FROM hr_employee
                WHERE tenant_id = ? AND user_id = ? AND deleted_at IS NULL
                ORDER BY id LIMIT 1
                """, Long.class, TenantContext.getOrDefault(), user.id());
        if (employeeIds.isEmpty()) {
            return null;
        }
        return doSummary(employeeIds.get(0), p, false);
    }

    private record LoginUserSelf(Long id) {
    }

    private static LoginUserSelf currentUserRef() {
        var user = com.huagong.erp.platform.auth.security.CurrentUser.get();
        return user == null ? null : new LoginUserSelf(user.id());
    }

    private PerformanceSummaryView doSummary(Long employeeId, String period, boolean scoped) {
        long tenantId = TenantContext.getOrDefault();
        String scope = scoped ? dataScopeService.conditionSql("s.dept_id", "e.user_id") : null;
        String sql = "SELECT s.*, d.name AS dept_name FROM hr_performance_summary s"
                + " LEFT JOIN sys_dept d ON d.tenant_id = s.tenant_id AND d.id = s.dept_id AND d.deleted_at IS NULL"
                + " LEFT JOIN hr_employee e ON e.id = s.employee_id AND e.tenant_id = s.tenant_id AND e.deleted_at IS NULL"
                + " WHERE s.tenant_id = ? AND s.employee_id = ? AND s.period = ? AND s.deleted_at IS NULL"
                + (scope != null ? " AND (" + scope + ")" : "");
        List<PerformanceSummaryView> rows = jdbc.query(sql, (rs, rowNum) -> new PerformanceSummaryView(
                rs.getLong("employee_id"), rs.getString("employee_no"),
                rs.getString("employee_name"), rs.getString("dept_name"),
                rs.getString("period"), rs.getBigDecimal("total_score"),
                rs.getString("grade"), rs.getBigDecimal("coefficient"),
                rs.getBigDecimal("performance_base"), rs.getBigDecimal("performance_amount"),
                rs.getString("status"), List.of()), tenantId, employeeId, period);
        if (rows.isEmpty()) {
            return null;
        }
        List<PerformanceScoreView> scores = jdbc.query("""
                SELECT metric_code, metric_name, actual_value, target_value, score, weight, weighted_score
                FROM hr_performance_score
                WHERE tenant_id = ? AND employee_id = ? AND period = ? AND deleted_at IS NULL
                ORDER BY id
                """, (rs, rowNum) -> new PerformanceScoreView(
                rs.getString("metric_code"), rs.getString("metric_name"),
                rs.getBigDecimal("actual_value"), rs.getBigDecimal("target_value"),
                rs.getBigDecimal("score"), rs.getBigDecimal("weight"),
                rs.getBigDecimal("weighted_score")), tenantId, employeeId, period);
        PerformanceSummaryView row = rows.get(0);
        return new PerformanceSummaryView(row.employeeId(), row.employeeNo(), row.employeeName(),
                row.deptName(), row.period(), row.totalScore(), row.grade(), row.coefficient(),
                row.performanceBase(), row.performanceAmount(), row.status(), scores);
    }

    public List<PerformanceTargetView> targets(Long employeeId, String period) {
        long tenantId = TenantContext.getOrDefault();
        String scope = dataScopeService.conditionSql("e.dept_id", "e.user_id");
        String sql = "SELECT t.employee_id, t.metric_code, t.target_value FROM hr_performance_target t"
                + " JOIN hr_employee e ON e.id = t.employee_id AND e.tenant_id = t.tenant_id AND e.deleted_at IS NULL"
                + " WHERE t.tenant_id = ? AND t.employee_id = ? AND t.period = ? AND t.deleted_at IS NULL"
                + (scope != null ? " AND (" + scope + ")" : "") + " ORDER BY t.metric_code";
        return jdbc.query(sql, (rs, rowNum) -> new PerformanceTargetView(
                rs.getLong("employee_id"), rs.getString("metric_code"),
                rs.getBigDecimal("target_value")), tenantId, employeeId, period);
    }

    @Transactional
    public void saveTarget(PerformanceTargetRequest request) {
        if (!request.period().matches("\\d{4}-\\d{2}")) {
            throw BizException.badRequest("考核周期格式应为 yyyy-MM");
        }
        long tenantId = TenantContext.getOrDefault();
        jdbc.update("""
                INSERT INTO hr_performance_target
                (id, tenant_id, employee_id, period, metric_code, target_value)
                VALUES (?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE target_value = VALUES(target_value)
                """, IdWorker.getId(), tenantId, request.employeeId(), request.period(),
                request.metricCode(), request.targetValue());
    }

    @Transactional
    public void withdrawApproval(Long employeeId, String period) {
        long tenantId = TenantContext.getOrDefault();
        List<Object[]> rows = jdbc.query(
                "SELECT id FROM hr_performance_summary WHERE tenant_id = ? AND employee_id = ? AND period = ? "
                        + "AND status = 'PENDING_APPROVAL' AND deleted_at IS NULL",
                (rs, rowNum) -> new Object[]{rs.getLong("id")}, tenantId, employeeId, period);
        if (rows.isEmpty()) {
            throw BizException.conflict("只有审批中的绩效可以撤回");
        }
        Long summaryId = (Long) rows.get(0)[0];
        approvalService.cancel("PERFORMANCE", summaryId);
        jdbc.update("UPDATE hr_performance_summary SET status = 'CALCULATED', updated_at = NOW(3) "
                + "WHERE tenant_id = ? AND id = ?", tenantId, summaryId);
    }

    public void submitApproval(Long employeeId, String period) {
        long tenantId = TenantContext.getOrDefault();
        java.util.List<Object[]> rows = jdbc.query("""
                SELECT id, employee_name, performance_amount, total_score, grade, coefficient, performance_base
                FROM hr_performance_summary
                WHERE tenant_id = ? AND employee_id = ? AND period = ?
                  AND status IN ('CALCULATED', 'CONFIRMED') AND deleted_at IS NULL
                """, (rs, rowNum) -> new Object[]{
                        rs.getLong("id"), rs.getString("employee_name"), rs.getBigDecimal("performance_amount"),
                        rs.getBigDecimal("total_score"), rs.getString("grade"),
                        rs.getBigDecimal("coefficient"), rs.getBigDecimal("performance_base")},
                tenantId, employeeId, period);
        if (rows.isEmpty()) {
            throw BizException.conflict("没有可提交审批的绩效");
        }
        Object[] row = rows.get(0);
        Long summaryId = (Long) row[0];
        String name = (String) row[1];
        BigDecimal amount = (BigDecimal) row[2];
        String payload;
        try {
            java.util.Map<String, Object> detailMap = new java.util.LinkedHashMap<>();
            detailMap.put("考核周期", period);
            detailMap.put("考核总分", row[3]);
            detailMap.put("绩效等级", row[4]);
            detailMap.put("绩效系数", row[5]);
            detailMap.put("绩效基数（元）", row[6]);
            detailMap.put("绩效工资（元）", amount);
            payload = objectMapper.writeValueAsString(detailMap);
        } catch (RuntimeException ex) {
            payload = "{}";
        }
        Long instanceId = approvalService.start("PERFORMANCE", summaryId, period,
                "绩效工资-" + name + "-" + period, amount, payload);
        if (instanceId == null) {
            throw BizException.badRequest("未配置 PERFORMANCE 审批流程，请先在审批流程中配置");
        }
        jdbc.update("""
                UPDATE hr_performance_summary SET status = 'PENDING_APPROVAL'
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, tenantId, summaryId);
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!"PERFORMANCE".equals(event.bizType()) || event.bizId() == null) {
            return;
        }
        long tenantId = TenantContext.getOrDefault();
        jdbc.update("""
                UPDATE hr_performance_summary
                SET status = ? WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, event.approved() ? "CONFIRMED" : "CALCULATED", tenantId, event.bizId());
    }

    @Transactional
    public void confirm(Long employeeId, String period) {
        long tenantId = TenantContext.getOrDefault();
        Long userId = CurrentUser.get() == null ? null : CurrentUser.get().id();
        int updated = jdbc.update("""
                UPDATE hr_performance_summary
                SET status = 'CONFIRMED', confirmed_at = NOW(3), confirmed_by = ?
                WHERE tenant_id = ? AND employee_id = ? AND period = ?
                  AND status = 'CALCULATED' AND deleted_at IS NULL
                """, userId, tenantId, employeeId, period);
        if (updated == 0) {
            throw BizException.conflict("只有已计算且未确认的绩效可以确认");
        }
    }

    @Transactional
    public void lock(Long employeeId, String period) {
        long tenantId = TenantContext.getOrDefault();
        Long userId = CurrentUser.get() == null ? null : CurrentUser.get().id();
        int updated = jdbc.update("""
                UPDATE hr_performance_summary
                SET status = 'LOCKED', locked_at = NOW(3), locked_by = ?
                WHERE tenant_id = ? AND employee_id = ? AND period = ?
                  AND status = 'CONFIRMED' AND deleted_at IS NULL
                """, userId, tenantId, employeeId, period);
        if (updated == 0) {
            throw BizException.conflict("只有已确认的绩效可以锁定");
        }
    }

    private BigDecimal actual(String dataSource, long tenantId, EmployeeRow employee, String period,
                             AttendanceReportService.MonthlyStat attendance) {
        return switch (dataSource) {
            case "CUSTOMER_COUNT" -> countOwned("crm_customer", "created_at", tenantId, employee, period);
            case "LEAD_COUNT" -> countOwned("crm_lead", "created_at", tenantId, employee, period);
            case "FOLLOW_UP_COUNT" -> countOwned("crm_follow_up", "created_at", tenantId, employee, period);
            case "CONTRACT_COUNT" -> contractCount(tenantId, employee, period, false);
            case "CONTRACT_AMOUNT" -> contractCount(tenantId, employee, period, true);
            case "RECEIPT_AMOUNT" -> receiptAmount(tenantId, employee, period);
            case "COMMISSION_AMOUNT" -> commissionAmount(tenantId, employee.id(), period);
            // Attendance metrics are derived from the daily settlement engine (hr_attendance_day).
            case "ABSENT_DAYS" -> attendance == null ? ZERO : BigDecimal.valueOf(attendance.absentDays());
            case "ATTENDANCE_DAYS" -> attendance == null ? ZERO : attendance.actualDays();
            // 已启用迟到扣款的员工不再通过绩效指标重复惩罚。
            case "LATE_COUNT" -> lateDeducted(employee) || attendance == null
                    ? ZERO : BigDecimal.valueOf(attendance.lateCount());
            case "LATE_MINUTES" -> lateDeducted(employee) || attendance == null
                    ? ZERO : BigDecimal.valueOf(attendance.lateMinutes());
            case "EARLY_COUNT" -> attendance == null ? ZERO : BigDecimal.valueOf(attendance.earlyCount());
            case "EARLY_MINUTES" -> attendance == null ? ZERO : BigDecimal.valueOf(attendance.earlyMinutes());
            case "MISSING_COUNT" -> attendance == null ? ZERO : BigDecimal.valueOf(attendance.missingCount());
            case "LEAVE_DAYS" -> attendance == null ? ZERO : attendance.leaveDays();
            case "OVERTIME_HOURS" -> attendance == null ? ZERO : attendance.overtimeHours();
            default -> ZERO;
        };
    }

    private boolean lateDeducted(EmployeeRow employee) {
        if (employee.userId() == null) {
            return false;
        }
        HrAttendanceGroup group = attendanceGroupService.getUserGroup(employee.userId());
        return group != null && Boolean.TRUE.equals(group.getLateDeductEnabled());
    }

    private BigDecimal countOwned(String table, String dateColumn, long tenantId, EmployeeRow employee, String period) {
        String ownerCond = employee.userId() != null ? "owner_id = ?" : "employee_id = ?";
        Long ownerKey = employee.userId() != null ? employee.userId() : employee.id();
        Long value = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                        + " WHERE tenant_id = ? AND " + ownerCond + " AND deleted_at IS NULL"
                        + " AND DATE_FORMAT(" + dateColumn + ", '%Y-%m') = ?",
                Long.class, tenantId, ownerKey, period);
        return value == null ? ZERO : BigDecimal.valueOf(value);
    }

    /** Only ACTIVE / COMPLETED contracts count as sales achievement (drafts and closed do not). */
    private BigDecimal contractCount(long tenantId, EmployeeRow employee, String period, boolean sumAmount) {
        String ownerCond = employee.userId() != null ? "owner_id = ?" : "employee_id = ?";
        Long ownerKey = employee.userId() != null ? employee.userId() : employee.id();
        String sql = "SELECT " + (sumAmount ? "COALESCE(SUM(total_amount), 0)" : "COUNT(*)") + " FROM sal_contract"
                + " WHERE tenant_id = ? AND " + ownerCond + " AND deleted_at IS NULL"
                + " AND status IN ('ACTIVE', 'COMPLETED')"
                + " AND DATE_FORMAT(COALESCE(sign_date, DATE(created_at)), '%Y-%m') = ?";
        BigDecimal value = jdbc.queryForObject(sql, BigDecimal.class, tenantId, ownerKey, period);
        return value == null ? ZERO : value;
    }

    /** Receipt credit goes to the contract owner (who owns the customer), not the finance clerk entering it. */
    private BigDecimal receiptAmount(long tenantId, EmployeeRow employee, String period) {
        Long ownerKey = employee.userId() != null ? employee.userId() : employee.id();
        BigDecimal value = jdbc.queryForObject("""
                SELECT COALESCE(SUM(r.amount), 0)
                FROM sal_receipt_record r
                LEFT JOIN sal_payment_plan p ON p.id = r.plan_id
                LEFT JOIN sal_contract c ON c.id = COALESCE(r.contract_id, p.contract_id) AND c.deleted_at IS NULL
                WHERE r.tenant_id = ? AND r.deleted_at IS NULL
                  AND DATE_FORMAT(COALESCE(r.receive_date, DATE(r.received_at)), '%Y-%m') = ?
                  AND COALESCE(c.owner_id, r.received_by) = ?
                """, BigDecimal.class, tenantId, period, ownerKey);
        return value == null ? ZERO : value;
    }

    /** Non-sales roles skip sales-result metrics unless admin explicitly set sales targets for them. */
    private boolean isSalesEligible(EmployeeRow employee, long tenantId, String period) {
        if (employee.userId() != null) {
            Long salesRoles = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM sys_user_role ur
                    JOIN sys_role r ON r.id = ur.role_id AND r.tenant_id = ur.tenant_id
                    WHERE ur.tenant_id = ? AND ur.user_id = ? AND r.code LIKE 'R_SALES%'
                    """, Long.class, tenantId, employee.userId());
            if (salesRoles != null && salesRoles > 0) {
                return true;
            }
        }
        Long customTargets = jdbc.queryForObject("""
                SELECT COUNT(*) FROM hr_performance_target t
                JOIN hr_performance_metric m ON m.code = t.metric_code AND m.tenant_id = t.tenant_id
                WHERE t.tenant_id = ? AND t.employee_id = ? AND t.period = ? AND t.deleted_at IS NULL
                  AND m.sales_only = 1
                """, Long.class, tenantId, employee.id(), period);
        return customTargets != null && customTargets > 0;
    }

    @Transactional
    public int confirmAll(String period) {
        Long userId = CurrentUser.get() == null ? null : CurrentUser.get().id();
        return jdbc.update("""
                UPDATE hr_performance_summary
                SET status = 'CONFIRMED', confirmed_at = NOW(3), confirmed_by = ?
                WHERE tenant_id = ? AND period = ? AND status = 'CALCULATED' AND deleted_at IS NULL
                """, userId, TenantContext.getOrDefault(), period);
    }

    @Transactional
    public int lockAll(String period) {
        Long userId = CurrentUser.get() == null ? null : CurrentUser.get().id();
        return jdbc.update("""
                UPDATE hr_performance_summary
                SET status = 'LOCKED', locked_at = NOW(3), locked_by = ?
                WHERE tenant_id = ? AND period = ? AND status = 'CONFIRMED' AND deleted_at IS NULL
                """, userId, TenantContext.getOrDefault(), period);
    }

    private BigDecimal commissionAmount(long tenantId, long employeeId, String period) {
        BigDecimal value = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM fin_commission
                WHERE tenant_id = ? AND employee_id = ? AND period = ? AND deleted_at IS NULL
                """, BigDecimal.class, tenantId, employeeId, period);
        return value == null ? ZERO : value;
    }

    private BigDecimal score(BigDecimal actual, BigDecimal target, String direction) {
        BigDecimal value;
        if ("LOWER_BETTER".equals(direction)) {
            if (target.signum() <= 0) {
                value = actual.signum() <= 0 ? new BigDecimal("120")
                        : new BigDecimal("100").subtract(actual.multiply(new BigDecimal("20")));
            } else if (actual.signum() <= 0) {
                value = new BigDecimal("120");
            } else {
                value = target.multiply(new BigDecimal("100"))
                        .divide(actual, 2, RoundingMode.HALF_UP);
            }
        } else if (target.signum() <= 0) {
            value = actual.signum() > 0 ? new BigDecimal("120") : ZERO;
        } else {
            value = actual.multiply(new BigDecimal("100"))
                    .divide(target, 2, RoundingMode.HALF_UP);
        }
        return value.max(ZERO).min(new BigDecimal("120")).setScale(2, RoundingMode.HALF_UP);
    }

    private record MetricRow(String code, String name, String dataSource, BigDecimal weight,
                             BigDecimal defaultTarget, String direction, boolean salesOnly) {
    }

    private record EmployeeRow(Long id, String employeeNo, String name, Long deptId, Long userId) {
    }
}
