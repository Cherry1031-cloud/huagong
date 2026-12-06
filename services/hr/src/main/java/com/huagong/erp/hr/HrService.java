package com.huagong.erp.hr;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class HrService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;

    public HrService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                     ObjectMapper json) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
    }

    // --------------------------------------------------------------- employees

    public PageResult<HrDtos.EmployeeView> employees(HrQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (name LIKE :keyword OR employee_no LIKE :keyword"
                    + " OR phone LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM hr_employee" + where,
                params, Long.class);
        List<HrDtos.EmployeeView> records = named.query("SELECT * FROM hr_employee" + where
                        + " ORDER BY id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new HrDtos.EmployeeView(
                        String.valueOf(rs.getLong("id")), rs.getString("employee_no"),
                        rs.getString("name"), rs.getString("gender"), rs.getString("phone"),
                        rs.getString("email"), rs.getString("id_card"),
                        nullableId(rs.getObject("company_id")), nullableId(rs.getObject("dept_id")),
                        nullableId(rs.getObject("post_id")), nullableId(rs.getObject("user_id")),
                        rs.getObject("hire_date", LocalDate.class), rs.getString("status"),
                        rs.getString("address"), rs.getString("emergency_contact"),
                        rs.getString("emergency_phone"), rs.getString("remark")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createEmployee(HrDtos.EmployeeRequest request) {
        long id = ids.next();
        String no = StringUtils.hasText(request.employeeNo()) ? request.employeeNo() : "E" + id;
        jdbc.update("""
                INSERT INTO hr_employee
                    (id, tenant_id, employee_no, name, gender, phone, email, id_card, company_id,
                     dept_id, post_id, user_id, hire_date, status, address, emergency_contact,
                     emergency_phone, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), no, request.name(), request.gender(),
                request.phone(), request.email(), request.idCard(), request.companyId(),
                request.deptId(), request.postId(), request.userId(), request.hireDate(),
                StringUtils.hasText(request.status()) ? request.status() : "ACTIVE",
                request.address(), request.emergencyContact(), request.emergencyPhone(),
                request.remark());
        event("EMPLOYEE", id, "employee.created", Map.of(
                "id", String.valueOf(id), "employeeNo", no));
        return id;
    }

    @Transactional
    public void updateEmployee(long id, HrDtos.EmployeeRequest request) {
        requireEmployee(id);
        int updated = jdbc.update("""
                UPDATE hr_employee SET employee_no = COALESCE(?, employee_no), name = ?,
                    gender = ?, phone = ?, email = ?, id_card = ?, company_id = ?, dept_id = ?,
                    post_id = ?, user_id = ?, hire_date = ?, status = ?, address = ?,
                    emergency_contact = ?, emergency_phone = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, StringUtils.hasText(request.employeeNo()) ? request.employeeNo() : null,
                request.name(), request.gender(), request.phone(), request.email(),
                request.idCard(), request.companyId(), request.deptId(), request.postId(),
                request.userId(), request.hireDate(),
                StringUtils.hasText(request.status()) ? request.status() : "ACTIVE",
                request.address(), request.emergencyContact(), request.emergencyPhone(),
                request.remark(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("员工不存在");
        }
    }

    @Transactional
    public void deleteEmployee(long id) {
        requireEmployee(id);
        jdbc.update("""
                UPDATE hr_employee SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    public List<HrDtos.ContractView> contracts(long employeeId) {
        requireEmployee(employeeId);
        return jdbc.query("""
                SELECT * FROM hr_employee_contract
                WHERE tenant_id = ? AND employee_id = ? AND deleted_at IS NULL ORDER BY id
                """, (rs, rowNum) -> new HrDtos.ContractView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("employee_id")),
                rs.getString("contract_no"), rs.getString("contract_type"),
                rs.getObject("start_date", LocalDate.class),
                rs.getObject("end_date", LocalDate.class), rs.getString("status"),
                rs.getString("remark")), TenantContext.tenantId(), employeeId);
    }

    @Transactional
    public long createContract(long employeeId, HrDtos.ContractRequest request) {
        requireEmployee(employeeId);
        long id = ids.next();
        jdbc.update("""
                INSERT INTO hr_employee_contract
                    (id, tenant_id, employee_id, contract_no, contract_type, start_date,
                     end_date, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), employeeId, request.contractNo(),
                StringUtils.hasText(request.contractType()) ? request.contractType() : "FIXED",
                request.startDate(), request.endDate(),
                StringUtils.hasText(request.status()) ? request.status() : "ACTIVE",
                request.remark());
        event("EMPLOYEE_CONTRACT", id, "employee_contract.created", Map.of(
                "id", String.valueOf(id), "employeeId", String.valueOf(employeeId)));
        return id;
    }

    @Transactional
    public void deleteContract(long employeeId, long contractId) {
        requireEmployee(employeeId);
        jdbc.update("""
                UPDATE hr_employee_contract SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND employee_id = ? AND tenant_id = ?
                """, contractId, employeeId, TenantContext.tenantId());
    }

    public List<HrDtos.ChangeView> changes(long employeeId) {
        requireEmployee(employeeId);
        return jdbc.query("""
                SELECT * FROM hr_employee_change
                WHERE tenant_id = ? AND employee_id = ? AND deleted_at IS NULL ORDER BY id DESC
                """, (rs, rowNum) -> new HrDtos.ChangeView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("employee_id")),
                rs.getString("change_type"), rs.getObject("effective_date", LocalDate.class),
                nullableId(rs.getObject("from_dept_id")), nullableId(rs.getObject("to_dept_id")),
                nullableId(rs.getObject("from_post_id")), nullableId(rs.getObject("to_post_id")),
                rs.getString("reason"), rs.getString("status")),
                TenantContext.tenantId(), employeeId);
    }

    @Transactional
    public long createChange(long employeeId, HrDtos.ChangeRequest request) {
        requireEmployee(employeeId);
        long id = ids.next();
        jdbc.update("""
                INSERT INTO hr_employee_change
                    (id, tenant_id, employee_id, change_type, effective_date, from_dept_id,
                     to_dept_id, from_post_id, to_post_id, reason, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DONE')
                """, id, TenantContext.tenantId(), employeeId, request.changeType(),
                request.effectiveDate(), request.fromDeptId(), request.toDeptId(),
                request.fromPostId(), request.toPostId(), request.reason());
        if ("RESIGN".equalsIgnoreCase(request.changeType())) {
            jdbc.update("""
                    UPDATE hr_employee SET status = 'RESIGNED', updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ?
                    """, employeeId, TenantContext.tenantId());
        } else {
            jdbc.update("""
                    UPDATE hr_employee SET dept_id = COALESCE(?, dept_id),
                        post_id = COALESCE(?, post_id), updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ?
                    """, request.toDeptId(), request.toPostId(), employeeId,
                    TenantContext.tenantId());
        }
        event("EMPLOYEE_CHANGE", id, "employee_change.created", Map.of(
                "id", String.valueOf(id), "employeeId", String.valueOf(employeeId),
                "changeType", request.changeType()));
        return id;
    }

    // ------------------------------------------------------------------ leaves

    public List<HrDtos.LeaveTypeView> leaveTypes() {
        ensureLeaveTypes();
        return jdbc.query("""
                SELECT * FROM hr_leave_type WHERE tenant_id = ? AND deleted_at IS NULL
                ORDER BY sort, id
                """, (rs, rowNum) -> new HrDtos.LeaveTypeView(
                String.valueOf(rs.getLong("id")), rs.getString("code"), rs.getString("name"),
                rs.getBigDecimal("annual_quota_days"), rs.getInt("status"), rs.getInt("sort")),
                TenantContext.tenantId());
    }

    @Transactional
    public long createLeaveType(HrDtos.LeaveTypeRequest request) {
        long id = ids.next();
        jdbc.update("""
                INSERT INTO hr_leave_type
                    (id, tenant_id, code, name, annual_quota_days, status, sort)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.code(), request.name(),
                request.annualQuotaDays(), request.status() == null ? 1 : request.status(),
                request.sort() == null ? 0 : request.sort());
        return id;
    }

    @Transactional
    public void updateLeaveType(long id, HrDtos.LeaveTypeRequest request) {
        jdbc.update("""
                UPDATE hr_leave_type SET code = ?, name = ?, annual_quota_days = ?, status = ?,
                    sort = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.code(), request.name(), request.annualQuotaDays(),
                request.status() == null ? 1 : request.status(),
                request.sort() == null ? 0 : request.sort(), id, TenantContext.tenantId());
    }

    @Transactional
    public void deleteLeaveType(long id) {
        jdbc.update("""
                UPDATE hr_leave_type SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    public PageResult<HrDtos.LeaveView> leaves(HrQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (query.getUserId() != null) {
            where.append(" AND user_id = :userId");
            params.addValue("userId", query.getUserId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (code LIKE :keyword OR reason LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM hr_leave_request" + where,
                params, Long.class);
        List<HrDtos.LeaveView> records = named.query("SELECT * FROM hr_leave_request" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new HrDtos.LeaveView(
                        String.valueOf(rs.getLong("id")), rs.getString("code"),
                        String.valueOf(rs.getLong("user_id")),
                        String.valueOf(rs.getLong("type_id")), rs.getString("type_name"),
                        rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class), rs.getBigDecimal("days"),
                        rs.getString("half_day"), rs.getString("reason"), rs.getString("status"),
                        rs.getObject("created_at", LocalDateTime.class)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    private void ensureLeaveTypes() {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM hr_leave_type WHERE tenant_id = ? AND deleted_at IS NULL
                """, Integer.class, TenantContext.tenantId());
        if (count != null && count > 0) {
            return;
        }
        String[][] types = {{"ANNUAL", "年假", "5.0"}, {"SICK", "病假", null},
                {"PERSONAL", "事假", null}, {"COMP", "调休", null}};
        int sort = 1;
        for (String[] type : types) {
            jdbc.update("""
                    INSERT INTO hr_leave_type
                        (id, tenant_id, code, name, annual_quota_days, status, sort)
                    VALUES (?, ?, ?, ?, ?, 1, ?)
                    """, ids.next(), TenantContext.tenantId(), type[0], type[1],
                    type[2] == null ? null : new BigDecimal(type[2]), sort++);
        }
    }

    @Transactional
    public long createLeave(HrDtos.LeaveRequest request) {
        ensureLeaveTypes();
        List<HrDtos.LeaveTypeView> types = jdbc.query("""
                SELECT * FROM hr_leave_type
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new HrDtos.LeaveTypeView(
                String.valueOf(rs.getLong("id")), rs.getString("code"), rs.getString("name"),
                rs.getBigDecimal("annual_quota_days"), rs.getInt("status"), rs.getInt("sort")),
                request.typeId(), TenantContext.tenantId());
        if (types.isEmpty()) {
            throw BizException.notFound("请假类型不存在");
        }
        long id = ids.next();
        long userId = request.userId() == null ? TenantContext.userId() : request.userId();
        jdbc.update("""
                INSERT INTO hr_leave_request
                    (id, tenant_id, code, user_id, type_id, type_name, start_date, end_date,
                     days, half_day, reason, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING')
                """, id, TenantContext.tenantId(), "QJ" + id, userId, request.typeId(),
                types.get(0).name(), request.startDate(), request.endDate(), request.days(),
                request.halfDay(), request.reason());
        event("LEAVE", id, "leave.created", Map.of(
                "id", String.valueOf(id), "userId", String.valueOf(userId)));
        return id;
    }

    @Transactional
    public void approveLeave(long id) {
        transitionLeave(id, "PENDING", "APPROVED");
        event("LEAVE", id, "leave.approved", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void rejectLeave(long id) {
        transitionLeave(id, "PENDING", "REJECTED");
        event("LEAVE", id, "leave.rejected", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void cancelLeave(long id) {
        int updated = jdbc.update("""
                UPDATE hr_leave_request SET status = 'CANCELLED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status IN ('PENDING','APPROVED')
                  AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("请假单状态不允许撤销");
        }
    }

    private void transitionLeave(long id, String from, String to) {
        int updated = jdbc.update("""
                UPDATE hr_leave_request SET status = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = ? AND deleted_at IS NULL
                """, to, id, TenantContext.tenantId(), from);
        if (updated == 0) {
            throw BizException.conflict("请假单状态不允许该操作");
        }
    }

    // -------------------------------------------------------------- attendance

    public PageResult<HrDtos.AttendanceView> attendance(HrQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getPeriod())) {
            where.append(" AND period = :period");
            params.addValue("period", query.getPeriod());
        }
        if (query.getUserId() != null) {
            where.append(" AND user_id = :userId");
            params.addValue("userId", query.getUserId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM hr_attendance" + where,
                params, Long.class);
        List<HrDtos.AttendanceView> records = named.query("SELECT * FROM hr_attendance" + where
                        + " ORDER BY period DESC, user_id LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new HrDtos.AttendanceView(
                        String.valueOf(rs.getLong("id")), rs.getString("period"),
                        String.valueOf(rs.getLong("user_id")),
                        rs.getBigDecimal("standard_days"), rs.getBigDecimal("attendance_days"),
                        rs.getBigDecimal("leave_days"), rs.getBigDecimal("absent_days"),
                        rs.getBigDecimal("overtime_hours"), rs.getInt("late_count"),
                        rs.getString("remark")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long saveAttendance(HrDtos.AttendanceRequest request) {
        List<Long> existing = jdbc.queryForList("""
                SELECT id FROM hr_attendance
                WHERE tenant_id = ? AND period = ? AND user_id = ?
                """, Long.class, TenantContext.tenantId(), request.period(), request.userId());
        long id = existing.isEmpty() ? ids.next() : existing.get(0);
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO hr_attendance
                        (id, tenant_id, period, user_id, standard_days, attendance_days,
                         leave_days, absent_days, overtime_hours, late_count, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, TenantContext.tenantId(), request.period(), request.userId(),
                    nz(request.standardDays()), nz(request.attendanceDays()),
                    nz(request.leaveDays()), nz(request.absentDays()),
                    nz(request.overtimeHours()), request.lateCount() == null ? 0
                            : request.lateCount(), request.remark());
        } else {
            jdbc.update("""
                    UPDATE hr_attendance SET standard_days = ?, attendance_days = ?,
                        leave_days = ?, absent_days = ?, overtime_hours = ?, late_count = ?,
                        remark = ?, updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ?
                    """, nz(request.standardDays()), nz(request.attendanceDays()),
                    nz(request.leaveDays()), nz(request.absentDays()),
                    nz(request.overtimeHours()), request.lateCount() == null ? 0
                            : request.lateCount(), request.remark(), id,
                    TenantContext.tenantId());
        }
        return id;
    }

    @Transactional
    public void deleteAttendance(long id) {
        jdbc.update("""
                UPDATE hr_attendance SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    // ------------------------------------------------------------------ salary

    public List<HrDtos.SalaryConfigView> salaryConfigs() {
        return jdbc.query("""
                SELECT * FROM hr_salary_config WHERE tenant_id = ? AND deleted_at IS NULL
                ORDER BY id
                """, (rs, rowNum) -> new HrDtos.SalaryConfigView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("user_id")),
                rs.getBigDecimal("base_salary"), rs.getBigDecimal("social_base"),
                rs.getBigDecimal("social_rate"), rs.getBigDecimal("fund_base"),
                rs.getBigDecimal("fund_rate"), rs.getInt("status"), rs.getString("remark")),
                TenantContext.tenantId());
    }

    @Transactional
    public long saveSalaryConfig(HrDtos.SalaryConfigRequest request) {
        List<Long> existing = jdbc.queryForList("""
                SELECT id FROM hr_salary_config WHERE tenant_id = ? AND user_id = ?
                """, Long.class, TenantContext.tenantId(), request.userId());
        long id = existing.isEmpty() ? ids.next() : existing.get(0);
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO hr_salary_config
                        (id, tenant_id, user_id, base_salary, social_base, social_rate,
                         fund_base, fund_rate, status, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, TenantContext.tenantId(), request.userId(),
                    request.baseSalary(), nz(request.socialBase()), nz(request.socialRate()),
                    nz(request.fundBase()), nz(request.fundRate()),
                    request.status() == null ? 1 : request.status(), request.remark());
        } else {
            jdbc.update("""
                    UPDATE hr_salary_config SET base_salary = ?, social_base = ?, social_rate = ?,
                        fund_base = ?, fund_rate = ?, status = ?, remark = ?, updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ?
                    """, request.baseSalary(), nz(request.socialBase()),
                    nz(request.socialRate()), nz(request.fundBase()), nz(request.fundRate()),
                    request.status() == null ? 1 : request.status(), request.remark(), id,
                    TenantContext.tenantId());
        }
        return id;
    }

    @Transactional
    public void deleteSalaryConfig(long id) {
        jdbc.update("""
                UPDATE hr_salary_config SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    public PageResult<HrDtos.PayrollView> payrolls(HrQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getPeriod())) {
            where.append(" AND period = :period");
            params.addValue("period", query.getPeriod());
        }
        if (query.getUserId() != null) {
            where.append(" AND user_id = :userId");
            params.addValue("userId", query.getUserId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM hr_payroll" + where,
                params, Long.class);
        List<HrDtos.PayrollView> records = named.query("SELECT * FROM hr_payroll" + where
                        + " ORDER BY period DESC, user_id LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new HrDtos.PayrollView(
                        String.valueOf(rs.getLong("id")), rs.getString("period"),
                        String.valueOf(rs.getLong("user_id")),
                        rs.getBigDecimal("base_salary"), rs.getBigDecimal("standard_days"),
                        rs.getBigDecimal("attendance_days"),
                        rs.getBigDecimal("attendance_deduction"),
                        rs.getBigDecimal("commission_amount"),
                        rs.getBigDecimal("social_insurance"), rs.getBigDecimal("housing_fund"),
                        rs.getBigDecimal("income_tax"), rs.getBigDecimal("gross_amount"),
                        rs.getBigDecimal("bonus_amount"), rs.getBigDecimal("deduction_amount"),
                        rs.getBigDecimal("net_amount"), rs.getString("status"),
                        rs.getString("remark")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public int generatePayroll(String period) {
        List<HrDtos.SalaryConfigView> configs = salaryConfigs().stream()
                .filter(config -> config.status() != null && config.status() == 1)
                .toList();
        int generated = 0;
        for (HrDtos.SalaryConfigView config : configs) {
            BigDecimal base = nz(config.baseSalary());
            List<Map<String, Object>> attendance = jdbc.queryForList("""
                    SELECT standard_days, absent_days FROM hr_attendance
                    WHERE tenant_id = ? AND period = ? AND user_id = ? AND deleted_at IS NULL
                    """, TenantContext.tenantId(), period, Long.valueOf(config.userId()));
            BigDecimal standard = attendance.isEmpty()
                    ? new BigDecimal("21.75")
                    : (BigDecimal) attendance.get(0).get("standard_days");
            BigDecimal absent = attendance.isEmpty()
                    ? BigDecimal.ZERO : (BigDecimal) attendance.get(0).get("absent_days");
            BigDecimal daily = standard.signum() == 0 ? BigDecimal.ZERO
                    : base.divide(standard, 2, RoundingMode.HALF_UP);
            BigDecimal attendanceDeduction = daily.multiply(absent)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal commission = nz(jdbc.queryForObject("""
                    SELECT COALESCE(SUM(amount), 0) FROM fin_commission
                    WHERE tenant_id = ? AND user_id = ? AND period = ? AND deleted_at IS NULL
                    """, BigDecimal.class, TenantContext.tenantId(),
                    Long.valueOf(config.userId()), period));
            BigDecimal social = nz(config.socialBase()).multiply(nz(config.socialRate()))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal fund = nz(config.fundBase()).multiply(nz(config.fundRate()))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal gross = base.subtract(attendanceDeduction).add(commission);
            BigDecimal net = gross.subtract(social).subtract(fund);

            List<Long> existing = jdbc.queryForList("""
                    SELECT id FROM hr_payroll
                    WHERE tenant_id = ? AND period = ? AND user_id = ?
                    """, Long.class, TenantContext.tenantId(), period,
                    Long.valueOf(config.userId()));
            if (existing.isEmpty()) {
                jdbc.update("""
                        INSERT INTO hr_payroll
                            (id, tenant_id, period, user_id, base_salary, standard_days,
                             attendance_days, attendance_deduction, commission_amount,
                             social_insurance, housing_fund, income_tax, gross_amount,
                             bonus_amount, deduction_amount, net_amount, status)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 0, 0, ?, 'DRAFT')
                        """, ids.next(), TenantContext.tenantId(), period,
                        Long.valueOf(config.userId()), base, standard,
                        standard.subtract(absent), attendanceDeduction, commission, social, fund,
                        gross, net);
                generated++;
            } else {
                jdbc.update("""
                        UPDATE hr_payroll SET base_salary = ?, standard_days = ?,
                            attendance_days = ?, attendance_deduction = ?, commission_amount = ?,
                            social_insurance = ?, housing_fund = ?, gross_amount = ?,
                            net_amount = ?, updated_at = NOW(3)
                        WHERE id = ? AND tenant_id = ? AND status = 'DRAFT'
                        """, base, standard, standard.subtract(absent), attendanceDeduction,
                        commission, social, fund, gross, net, existing.get(0),
                        TenantContext.tenantId());
            }
        }
        event("PAYROLL", Math.abs(period.hashCode()), "payroll.generated",
                Map.of("period", period, "count", generated));
        return generated;
    }

    @Transactional
    public void payPayroll(long id) {
        int updated = jdbc.update("""
                UPDATE hr_payroll SET status = 'PAID', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status IN ('DRAFT','APPROVED')
                  AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("工资单状态不允许发放");
        }
        event("PAYROLL", id, "payroll.paid", Map.of("id", String.valueOf(id)));
    }

    // -------------------------------------------------------------- commission

    public List<HrDtos.CommissionRuleView> commissionRules() {
        return jdbc.query("""
                SELECT * FROM fin_commission_rule
                WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY min_profit
                """, (rs, rowNum) -> new HrDtos.CommissionRuleView(
                String.valueOf(rs.getLong("id")), rs.getString("name"),
                rs.getBigDecimal("min_profit"), rs.getBigDecimal("max_profit"),
                rs.getBigDecimal("rate"), rs.getInt("status"), rs.getString("remark")),
                TenantContext.tenantId());
    }

    @Transactional
    public long createCommissionRule(HrDtos.CommissionRuleRequest request) {
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_commission_rule
                    (id, tenant_id, name, min_profit, max_profit, rate, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.name(), request.minProfit(),
                request.maxProfit(), request.rate(),
                request.status() == null ? 1 : request.status(), request.remark());
        return id;
    }

    @Transactional
    public void updateCommissionRule(long id, HrDtos.CommissionRuleRequest request) {
        jdbc.update("""
                UPDATE fin_commission_rule SET name = ?, min_profit = ?, max_profit = ?,
                    rate = ?, status = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.name(), request.minProfit(), request.maxProfit(), request.rate(),
                request.status() == null ? 1 : request.status(), request.remark(), id,
                TenantContext.tenantId());
    }

    @Transactional
    public void deleteCommissionRule(long id) {
        jdbc.update("""
                UPDATE fin_commission_rule SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    public PageResult<HrDtos.CommissionView> commissions(HrQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getPeriod())) {
            where.append(" AND period = :period");
            params.addValue("period", query.getPeriod());
        }
        if (query.getUserId() != null) {
            where.append(" AND user_id = :userId");
            params.addValue("userId", query.getUserId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM fin_commission" + where,
                params, Long.class);
        List<HrDtos.CommissionView> records = named.query("SELECT * FROM fin_commission"
                        + where + " ORDER BY period DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new HrDtos.CommissionView(
                        String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("contract_id")),
                        rs.getString("contract_code"), rs.getString("contract_title"),
                        String.valueOf(rs.getLong("user_id")),
                        rs.getBigDecimal("gross_profit"), rs.getBigDecimal("rate"),
                        rs.getBigDecimal("amount"), rs.getString("period"),
                        rs.getString("status"), rs.getString("remark")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createCommission(HrDtos.CommissionRequest request) {
        List<HrDtos.CommissionRuleView> rules = commissionRules().stream()
                .filter(rule -> rule.status() != null && rule.status() == 1)
                .filter(rule -> request.grossProfit().compareTo(nz(rule.minProfit())) >= 0)
                .filter(rule -> rule.maxProfit() == null
                        || request.grossProfit().compareTo(rule.maxProfit()) <= 0)
                .toList();
        if (rules.isEmpty()) {
            throw BizException.conflict("没有匹配的提成规则");
        }
        BigDecimal rate = rules.get(rules.size() - 1).rate();
        BigDecimal amount = request.grossProfit().multiply(rate)
                .setScale(4, RoundingMode.HALF_UP);
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_commission
                    (id, tenant_id, contract_id, contract_code, contract_title, user_id,
                     gross_profit, rate, amount, period, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)
                """, id, TenantContext.tenantId(), request.contractId(),
                request.contractCode(), request.contractTitle(), request.userId(),
                request.grossProfit(), rate, amount, request.period(), request.remark());
        event("COMMISSION", id, "commission.created", Map.of(
                "id", String.valueOf(id), "amount", amount));
        return id;
    }

    @Transactional
    public void payCommission(long id) {
        int updated = jdbc.update("""
                UPDATE fin_commission SET status = 'PAID', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status IN ('PENDING','APPROVED')
                  AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("提成状态不允许发放");
        }
        event("COMMISSION", id, "commission.paid", Map.of("id", String.valueOf(id)));
    }

    // ----------------------------------------------------------------- helpers

    private void requireEmployee(long id) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM hr_employee
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, Integer.class, id, TenantContext.tenantId());
        if (count == null || count == 0) {
            throw BizException.notFound("员工不存在");
        }
    }

    private MapSqlParameterSource params(HrQuery query) {
        return new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
    }

    private void event(String aggregateType, long id, String eventType, Map<?, ?> payload) {
        outbox.append(aggregateType, String.valueOf(id), eventType,
                json.writeValueAsString(payload));
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String nullableId(Object value) {
        return value instanceof Number number ? String.valueOf(number.longValue()) : null;
    }
}
