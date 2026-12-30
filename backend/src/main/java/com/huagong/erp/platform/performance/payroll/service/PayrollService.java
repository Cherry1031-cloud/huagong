package com.huagong.erp.platform.performance.payroll.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.hr.employee.entity.HrEmployee;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendance;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.service.AttendanceAggregateService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceGroupService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceService;
import com.huagong.erp.platform.performance.commission.service.CommissionService;
import com.huagong.erp.platform.performance.payroll.dto.PayrollQuery;
import com.huagong.erp.platform.performance.payroll.dto.PayrollUpdateRequest;
import com.huagong.erp.platform.performance.payroll.dto.PayrollView;
import com.huagong.erp.platform.performance.payroll.entity.HrPayroll;
import com.huagong.erp.platform.performance.payroll.mapper.HrPayrollMapper;
import com.huagong.erp.platform.performance.salary.entity.HrSalaryConfig;
import com.huagong.erp.platform.performance.salary.service.SalaryConfigService;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PayrollService {

    public static final String DRAFT = "DRAFT";
    public static final String PAID = "PAID";

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final com.huagong.erp.platform.finance.ledger.service.LedgerPostingService ledgerPostingService;
    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;
    private final HrPayrollMapper payrollMapper;
    private final EmployeeDirectory employeeDirectory;
    private final JdbcTemplate jdbc;
    private final SalaryConfigService salaryConfigService;
    private final CommissionService commissionService;
    private final AttendanceService attendanceService;
    private final AttendanceAggregateService attendanceAggregateService;
    private final AttendanceGroupService attendanceGroupService;
    private final IncomeTaxService incomeTaxService;
    private final SysUserMapper userMapper;
    private final HrEmployeeMapper employeeMapper;
    private final CompanyService companyService;

    @Transactional
    public int generate(String period) {
        List<HrSalaryConfig> configs = salaryConfigService.activeConfigs();
        int changed = 0;
        for (HrSalaryConfig config : configs) {
            HrPayroll payroll = payrollMapper.selectOne(Wrappers.<HrPayroll>lambdaQuery()
                    .eq(HrPayroll::getPeriod, period)
                    .eq(HrPayroll::getUserId, config.getUserId())
                    .last("limit 1"));
            if (payroll != null && PAID.equals(payroll.getStatus())) {
                continue;
            }
            BigDecimal commission = money(commissionService.sumByUserAndPeriod(config.getUserId(), period));
            BigDecimal base = money(config.getBaseSalary());
            HrAttendance attendance = attendanceAggregateService.effectiveAttendance(period, config.getUserId());
            if (attendance == null) {
                attendance = attendanceService.find(period, config.getUserId());
            }
            if (payroll == null) {
                payroll = new HrPayroll();
                payroll.setCompanyId(companyForUser(config.getUserId()));
                payroll.setPeriod(period);
                payroll.setUserId(config.getUserId());
                employeeDirectory.fill(payroll, config.getUserId());
                applyPerformance(payroll);
                payroll.setBonusAmount(ZERO);
                payroll.setDeductionAmount(ZERO);
                payroll.setLateDeduction(ZERO);
                payroll.setStatus(DRAFT);
                applyGenerated(payroll, config, attendance, base, commission);
                payrollMapper.insert(payroll);
            } else {
                applyGenerated(payroll, config, attendance, base, commission);
                applyPerformance(payroll);
                payrollMapper.updateById(payroll);
            }
            changed++;
        }
        return changed;
    }

    public PayrollView get(Long id) {
        HrPayroll payroll = require(id);
        assertCompany(payroll);
        SysUser user = payroll.getUserId() == null ? null : userMapper.selectById(payroll.getUserId());
        return toView(payroll, user, attendanceChanged(payroll));
    }

    public PageResult<PayrollView> myPage(Long userId, PageParam query) {
        Page<HrPayroll> page = payrollMapper.selectPage(query.toPage(),
                Wrappers.<HrPayroll>lambdaQuery()
                        .eq(HrPayroll::getUserId, userId)
                        .orderByDesc(HrPayroll::getPeriod)
                        .orderByDesc(HrPayroll::getId));
        SysUser user = userMapper.selectById(userId);
        return new PageResult<>(page.getRecords().stream()
                .map(payroll -> toView(payroll, user, attendanceChanged(payroll))).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PageResult<PayrollView> page(PayrollQuery query) {
        String period = StringUtils.hasText(query.getPeriod()) ? query.getPeriod() : YearMonth.now().toString();
        var wrapper = Wrappers.<HrPayroll>lambdaQuery().eq(HrPayroll::getPeriod, period);
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            Set<Long> userIds = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                            .and(w -> w.like(SysUser::getUsername, keyword).or().like(SysUser::getRealName, keyword)))
                    .stream().map(SysUser::getId).collect(Collectors.toSet());
            if (userIds.isEmpty()) {
                return new PageResult<>(List.of(), 0, query.getCurrent(), query.getSize());
            }
            wrapper.in(HrPayroll::getUserId, userIds);
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(HrPayroll::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(HrPayroll::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(HrPayroll::getEmployeeDeptId, query.getDeptId());
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(HrPayroll::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(HrPayroll::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, HrPayroll::getEmployeeDeptId, HrPayroll::getUserId);
        wrapper.orderByAsc(HrPayroll::getUserId).orderByDesc(HrPayroll::getId);

        Page<HrPayroll> page = payrollMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public void update(Long id, PayrollUpdateRequest request) {
        HrPayroll payroll = require(id);
        assertCompany(payroll);
        if (!DRAFT.equals(payroll.getStatus())) {
            throw BizException.conflict("已发放的工资单不能修改");
        }
        BigDecimal bonus = request.bonusAmount() == null ? ZERO : request.bonusAmount();
        BigDecimal deduction = request.deductionAmount() == null ? ZERO : request.deductionAmount();
        payroll.setBonusAmount(bonus);
        payroll.setDeductionAmount(deduction);
        if (request.specialDeduction() != null) {
            payroll.setSpecialDeduction(request.specialDeduction());
        }
        recalculate(payroll);
        if (request.remark() != null) {
            payroll.setRemark(request.remark());
        }
        payrollMapper.updateById(payroll);
    }

    @Transactional
    public void pay(Long id) {
        HrPayroll payroll = require(id);
        assertCompany(payroll);
        if (!DRAFT.equals(payroll.getStatus())) {
            throw BizException.conflict("工资单已发放");
        }
        payroll.setStatus(PAID);
        payroll.setPaidAt(java.time.LocalDateTime.now());
        payrollMapper.updateById(payroll);
        ledgerPostingService.postPayrollPayment(payroll);
    }

    private Long companyForUser(Long userId) {
        HrEmployee employee = employeeMapper.selectOne(Wrappers.<HrEmployee>lambdaQuery()
                .eq(HrEmployee::getUserId, userId)
                .last("limit 1"));
        if (employee != null && employee.getCompanyId() != null) {
            return employee.getCompanyId();
        }
        return companyService.resolveForCreate();
    }

    private void assertCompany(HrPayroll payroll) {
        if (payroll.getCompanyId() != null) {
            companyService.assertAccess(payroll.getCompanyId());
        }
    }

    private void applyPerformance(HrPayroll payroll) {
        payroll.setPerformanceCoefficient(ZERO);
        payroll.setPerformanceAmount(ZERO);
        if (payroll.getEmployeeId() == null || payroll.getPeriod() == null) {
            return;
        }
        java.util.List<java.math.BigDecimal[]> rows = jdbc.query("""
                SELECT coefficient, performance_amount FROM hr_performance_summary
                WHERE tenant_id = ? AND employee_id = ? AND period = ?
                  AND status = 'LOCKED' AND deleted_at IS NULL
                """, (rs, rowNum) -> new java.math.BigDecimal[]{
                        rs.getBigDecimal("coefficient"), rs.getBigDecimal("performance_amount")},
                TenantContext.getOrDefault(), payroll.getEmployeeId(), payroll.getPeriod());
        if (!rows.isEmpty()) {
            payroll.setPerformanceCoefficient(rows.get(0)[0] == null ? ZERO : rows.get(0)[0]);
            payroll.setPerformanceAmount(rows.get(0)[1] == null ? ZERO : rows.get(0)[1]);
        }
    }

    private void applyGenerated(HrPayroll payroll, HrSalaryConfig config, HrAttendance attendance,
                                BigDecimal base, BigDecimal commission) {
        BigDecimal standard = attendance == null || attendance.getStandardDays() == null
                ? new BigDecimal("21.75") : attendance.getStandardDays();
        BigDecimal actual = attendance == null || attendance.getAttendanceDays() == null
                ? standard : attendance.getAttendanceDays();
        BigDecimal absent = attendance == null || attendance.getAbsentDays() == null
                ? BigDecimal.ZERO : attendance.getAbsentDays();

        BigDecimal attendanceDeduction = standard.signum() > 0
                ? base.divide(standard, 4, RoundingMode.HALF_UP).multiply(absent)
                        .setScale(2, RoundingMode.HALF_UP)
                : ZERO;
        BigDecimal lateDeduction = calculateLateDeduction(payroll, config.getUserId(), attendance);
        BigDecimal social = money2(nz(config.getSocialBase()).multiply(nz(config.getSocialRate())));
        BigDecimal fund = money2(nz(config.getFundBase()).multiply(nz(config.getFundRate())));

        payroll.setBaseSalary(base);
        payroll.setStandardDays(standard);
        payroll.setAttendanceDays(actual);
        payroll.setAttendanceDeduction(attendanceDeduction);
        payroll.setLateDeduction(lateDeduction);
        payroll.setCommissionAmount(commission);
        payroll.setSocialInsurance(social);
        payroll.setHousingFund(fund);
        recalculate(payroll);
    }

    private void recalculate(HrPayroll payroll) {
        BigDecimal base = money(payroll.getBaseSalary());
        BigDecimal commission = money(payroll.getCommissionAmount());
        BigDecimal performance = money(payroll.getPerformanceAmount());
        BigDecimal bonus = money(payroll.getBonusAmount());
        BigDecimal attendanceDeduction = money(payroll.getAttendanceDeduction());
        BigDecimal lateDeduction = money(payroll.getLateDeduction());
        BigDecimal social = money(payroll.getSocialInsurance());
        BigDecimal fund = money(payroll.getHousingFund());
        BigDecimal otherDeduction = money(payroll.getDeductionAmount());

        BigDecimal gross = base.add(commission).add(performance).add(bonus);
        BigDecimal special = money(payroll.getSpecialDeduction());
        BigDecimal currentTaxable = gross.subtract(attendanceDeduction).subtract(lateDeduction).subtract(social)
                .subtract(fund).subtract(special).subtract(new BigDecimal("5000")).max(BigDecimal.ZERO);
        BigDecimal ytdTaxable = ZERO;
        BigDecimal ytdTaxPaid = ZERO;
        if (StringUtils.hasText(payroll.getPeriod()) && payroll.getUserId() != null) {
            String year = payroll.getPeriod().substring(0, 4);
            List<HrPayroll> prior = payrollMapper.selectList(Wrappers.<HrPayroll>lambdaQuery()
                    .eq(HrPayroll::getUserId, payroll.getUserId())
                    .likeRight(HrPayroll::getPeriod, year)
                    .lt(HrPayroll::getPeriod, payroll.getPeriod())
                    .eq(HrPayroll::getStatus, PAID)
                    .ne(payroll.getId() != null, HrPayroll::getId, payroll.getId()));
            for (HrPayroll row : prior) {
                BigDecimal rowTaxable = money(row.getGrossAmount())
                        .subtract(money(row.getAttendanceDeduction()))
                        .subtract(money(row.getLateDeduction()))
                        .subtract(money(row.getSocialInsurance()))
                        .subtract(money(row.getHousingFund()))
                        .subtract(money(row.getSpecialDeduction()))
                        .subtract(new BigDecimal("5000")).max(BigDecimal.ZERO);
                ytdTaxable = ytdTaxable.add(rowTaxable);
                ytdTaxPaid = ytdTaxPaid.add(money(row.getIncomeTax()));
            }
        }
        BigDecimal tax = incomeTaxService.cumulativeTax(ytdTaxable, currentTaxable, ytdTaxPaid);
        BigDecimal net = gross.subtract(attendanceDeduction).subtract(lateDeduction).subtract(social).subtract(fund)
                .subtract(tax).subtract(otherDeduction);

        payroll.setGrossAmount(money(gross));
        payroll.setIncomeTax(tax);
        payroll.setNetAmount(money(net));
    }

    /**
     * 迟到扣款按工资单上的规则快照计算；首次生成时读取员工当前考勤组规则并写入快照，
     * 之后修改考勤组规则不会改写已生成工资单（历史月份重算仍按当时规则）。
     */
    private BigDecimal calculateLateDeduction(HrPayroll payroll, Long userId, HrAttendance attendance) {
        if (payroll == null || attendance == null) {
            return ZERO;
        }
        String mode = payroll.getLateDeductMode();
        BigDecimal amount = payroll.getLateDeductAmount();
        if (mode == null) {
            HrAttendanceGroup group = userId == null ? null : attendanceGroupService.getUserGroup(userId);
            if (group == null || !Boolean.TRUE.equals(group.getLateDeductEnabled())) {
                mode = "NONE";
                amount = ZERO;
                payroll.setLateDeductFreeCount(0);
                payroll.setLateDeductCap(ZERO);
            } else {
                mode = "PER_MINUTE".equalsIgnoreCase(group.getLateDeductMode()) ? "PER_MINUTE" : "PER_TIME";
                amount = nz(group.getLateDeductAmount());
                payroll.setLateDeductFreeCount(group.getLateDeductFreeCount() == null
                        ? 0 : Math.max(0, group.getLateDeductFreeCount()));
                payroll.setLateDeductCap(nz(group.getLateDeductCap()));
            }
            payroll.setLateDeductMode(mode);
            payroll.setLateDeductAmount(amount);
        }
        int lateCount = attendance.getLateCount() == null ? 0 : Math.max(0, attendance.getLateCount());
        int lateMinutes = attendance.getLateMinutes() == null ? 0 : Math.max(0, attendance.getLateMinutes());
        payroll.setLateCountSnapshot(lateCount);
        payroll.setLateMinutesSnapshot(lateMinutes);
        if ("NONE".equals(mode) || amount == null || amount.signum() <= 0) {
            return ZERO;
        }
        int freeCount = payroll.getLateDeductFreeCount() == null
                ? 0 : Math.max(0, payroll.getLateDeductFreeCount());
        BigDecimal raw;
        if ("PER_MINUTE".equalsIgnoreCase(mode)) {
            raw = amount.multiply(BigDecimal.valueOf(lateMinutes));
        } else {
            raw = amount.multiply(BigDecimal.valueOf(Math.max(0, lateCount - freeCount)));
        }
        BigDecimal cap = nz(payroll.getLateDeductCap());
        if (cap.signum() > 0 && raw.compareTo(cap) > 0) {
            raw = cap;
        }
        return raw.setScale(2, RoundingMode.HALF_UP);
    }

    /** 工资单生成后考勤日结算又发生变化时，提示重新生成工资单。 */
    private boolean attendanceChanged(HrPayroll payroll) {
        if (payroll == null || payroll.getUserId() == null || payroll.getPeriod() == null
                || payroll.getLateCountSnapshot() == null) {
            return false;
        }
        HrAttendance current = attendanceAggregateService.effectiveAttendance(
                payroll.getPeriod(), payroll.getUserId());
        if (current == null) {
            return false;
        }
        int currentCount = current.getLateCount() == null ? 0 : current.getLateCount();
        int currentMinutes = current.getLateMinutes() == null ? 0 : current.getLateMinutes();
        if (currentCount != payroll.getLateCountSnapshot()
                || currentMinutes != (payroll.getLateMinutesSnapshot() == null ? 0 : payroll.getLateMinutesSnapshot())) {
            return true;
        }
        return current.getAttendanceDays() != null && payroll.getAttendanceDays() != null
                && current.getAttendanceDays().compareTo(payroll.getAttendanceDays()) != 0;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal money2(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private HrPayroll require(Long id) {
        HrPayroll payroll = payrollMapper.selectById(id);
        if (payroll == null) {
            throw BizException.notFound("工资单不存在");
        }
        return payroll;
    }

    private PayrollView toView(HrPayroll payroll, SysUser user, boolean attendanceChanged) {
        return new PayrollView(payroll.getId(), payroll.getPeriod(), payroll.getUserId(),
                user == null ? null : user.getUsername(),
                payroll.getEmployeeName() != null ? payroll.getEmployeeName()
                        : (user == null ? null : user.getRealName()),
                payroll.getEmployeeNo(),
                payroll.getBaseSalary(), payroll.getStandardDays(), payroll.getAttendanceDays(),
                payroll.getAttendanceDeduction(), payroll.getLateDeduction(),
                payroll.getLateCountSnapshot(), payroll.getLateMinutesSnapshot(), attendanceChanged,
                payroll.getCommissionAmount(),
                payroll.getPerformanceCoefficient(), payroll.getPerformanceAmount(),
                payroll.getSocialInsurance(), payroll.getHousingFund(),
                payroll.getSpecialDeduction(), payroll.getIncomeTax(),
                payroll.getGrossAmount(), payroll.getBonusAmount(), payroll.getDeductionAmount(),
                payroll.getNetAmount(), payroll.getStatus(), payroll.getRemark(), payroll.getCreatedAt());
    }

    private List<PayrollView> toViews(List<HrPayroll> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = records.stream().map(HrPayroll::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysUser> users = userIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, user -> user));
        return records.stream()
                .map(payroll -> toView(payroll, users.get(payroll.getUserId()), false)).toList();
    }
}
