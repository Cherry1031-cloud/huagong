package com.huagong.erp.platform.performance;

import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendance;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.service.AttendanceAggregateService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceGroupService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceService;
import com.huagong.erp.platform.performance.commission.service.CommissionService;
import com.huagong.erp.platform.performance.payroll.entity.HrPayroll;
import com.huagong.erp.platform.performance.payroll.mapper.HrPayrollMapper;
import com.huagong.erp.platform.performance.payroll.service.IncomeTaxService;
import com.huagong.erp.platform.performance.payroll.service.PayrollService;
import com.huagong.erp.platform.performance.salary.service.SalaryConfigService;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the late-deduction formula on payroll generation, including
 * the rule snapshot that protects generated payroll from later rule changes.
 */
@ExtendWith(MockitoExtension.class)
class PayrollLateDeductionTest {

    @Mock
    private DataScopeService dataScopeService;
    @Mock
    private HrPayrollMapper payrollMapper;
    @Mock
    private EmployeeDirectory employeeDirectory;
    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private SalaryConfigService salaryConfigService;
    @Mock
    private CommissionService commissionService;
    @Mock
    private AttendanceService attendanceService;
    @Mock
    private AttendanceAggregateService attendanceAggregateService;
    @Mock
    private AttendanceGroupService attendanceGroupService;
    @Mock
    private IncomeTaxService incomeTaxService;
    @Mock
    private SysUserMapper userMapper;
    @Mock
    private HrEmployeeMapper employeeMapper;
    @Mock
    private CompanyService companyService;

    @InjectMocks
    private PayrollService service;

    private static HrAttendanceGroup group(boolean enabled, String mode, String amount, int freeCount, String cap) {
        HrAttendanceGroup group = new HrAttendanceGroup();
        group.setLateDeductEnabled(enabled);
        group.setLateDeductMode(mode);
        group.setLateDeductAmount(amount == null ? null : new BigDecimal(amount));
        group.setLateDeductFreeCount(freeCount);
        group.setLateDeductCap(cap == null ? null : new BigDecimal(cap));
        return group;
    }

    private static HrPayroll snapshot(String mode, String amount, int freeCount, String cap) {
        HrPayroll payroll = new HrPayroll();
        payroll.setLateDeductMode(mode);
        payroll.setLateDeductAmount(amount == null ? null : new BigDecimal(amount));
        payroll.setLateDeductFreeCount(freeCount);
        payroll.setLateDeductCap(cap == null ? null : new BigDecimal(cap));
        return payroll;
    }

    private static HrAttendance attendance(int lateCount, int lateMinutes) {
        HrAttendance attendance = new HrAttendance();
        attendance.setLateCount(lateCount);
        attendance.setLateMinutes(lateMinutes);
        return attendance;
    }

    private BigDecimal deduct(HrPayroll payroll, Long userId, HrAttendance attendance) {
        return ReflectionTestUtils.invokeMethod(service, "calculateLateDeduction", payroll, userId, attendance);
    }

    @Test
    void perTimeChargesAfterMonthlyFreeCount() {
        HrPayroll payroll = snapshot("PER_TIME", "50", 1, "0");

        // 3 late times - 1 free = 2 * 50.
        assertThat(deduct(payroll, 7L, attendance(3, 90))).isEqualByComparingTo("100.00");
        assertThat(payroll.getLateCountSnapshot()).isEqualTo(3);
        assertThat(payroll.getLateMinutesSnapshot()).isEqualTo(90);
    }

    @Test
    void perTimeWithinFreeCountIsNotCharged() {
        HrPayroll payroll = snapshot("PER_TIME", "50", 2, "0");

        assertThat(deduct(payroll, 7L, attendance(2, 30))).isEqualByComparingTo("0.00");
    }

    @Test
    void perTimeRespectsMonthlyCap() {
        HrPayroll payroll = snapshot("PER_TIME", "50", 0, "80");

        // Raw 150, capped at 80.
        assertThat(deduct(payroll, 7L, attendance(3, 90))).isEqualByComparingTo("80.00");
    }

    @Test
    void perMinuteUsesLateMinutesAndIgnoresFreeCount() {
        HrPayroll payroll = snapshot("PER_MINUTE", "2.5", 3, "0");

        assertThat(deduct(payroll, 7L, attendance(2, 37))).isEqualByComparingTo("92.50");
    }

    @Test
    void snapshotIgnoresLaterRuleChanges() {
        // Stored snapshot: 50/time, no free count; current group may have changed.
        HrPayroll payroll = snapshot("PER_TIME", "50", 0, "0");

        assertThat(deduct(payroll, 7L, attendance(3, 90))).isEqualByComparingTo("150.00");
        verify(attendanceGroupService, never()).getUserGroup(any());
    }

    @Test
    void firstGenerationCopiesGroupRuleIntoSnapshot() {
        HrPayroll payroll = new HrPayroll();
        when(attendanceGroupService.getUserGroup(7L))
                .thenReturn(group(true, "PER_TIME", "50", 1, "0"));

        assertThat(deduct(payroll, 7L, attendance(3, 90))).isEqualByComparingTo("100.00");
        assertThat(payroll.getLateDeductMode()).isEqualTo("PER_TIME");
        assertThat(payroll.getLateDeductAmount()).isEqualByComparingTo("50");
        assertThat(payroll.getLateDeductFreeCount()).isEqualTo(1);
        assertThat(payroll.getLateCountSnapshot()).isEqualTo(3);
    }

    @Test
    void disabledGroupStoresNoneAndStaysZeroEvenIfRuleIsEnabledLater() {
        HrPayroll payroll = new HrPayroll();
        when(attendanceGroupService.getUserGroup(7L))
                .thenReturn(group(false, "PER_TIME", "50", 0, "0"));

        assertThat(deduct(payroll, 7L, attendance(5, 100))).isEqualByComparingTo("0.00");
        assertThat(payroll.getLateDeductMode()).isEqualTo("NONE");

        // Even if the group rule changes later, the snapshot keeps it exempt.
        assertThat(deduct(payroll, 7L, attendance(5, 100))).isEqualByComparingTo("0.00");
        verify(attendanceGroupService, times(1)).getUserGroup(7L);
    }

    @Test
    void missingGroupOrAttendanceReturnsZero() {
        HrPayroll payroll = new HrPayroll();
        when(attendanceGroupService.getUserGroup(7L)).thenReturn(null);

        assertThat(deduct(payroll, 7L, attendance(5, 100))).isEqualByComparingTo("0.00");
        assertThat(deduct(payroll, 7L, null)).isEqualByComparingTo("0.00");
        assertThat(deduct(null, 7L, attendance(5, 100))).isEqualByComparingTo("0.00");
    }
}
