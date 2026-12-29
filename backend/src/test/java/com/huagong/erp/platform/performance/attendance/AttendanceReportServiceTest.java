package com.huagong.erp.platform.performance.attendance;

import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceDay;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceDayMapper;
import com.huagong.erp.platform.performance.attendance.service.AttendanceDayService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceGroupService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceReportService;
import com.huagong.erp.platform.performance.attendance.service.ShiftService;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit tests for monthly attendance aggregation:
 * full-day leave counts leave only, half-day leave counts 0.5 attendance + 0.5 leave.
 */
@ExtendWith(MockitoExtension.class)
class AttendanceReportServiceTest {

    @Mock
    private HrAttendanceDayMapper dayMapper;
    @Mock
    private SysUserMapper userMapper;
    @Mock
    private AttendanceDayService dayService;
    @Mock
    private AttendanceGroupService groupService;
    @Mock
    private ShiftService shiftService;

    @InjectMocks
    private AttendanceReportService service;

    private static HrAttendanceDay day(String dayType, String status, String inTime,
                                       String leaveDays, String remark) {
        HrAttendanceDay day = new HrAttendanceDay();
        day.setUserId(7L);
        day.setWorkDate(LocalDate.of(2026, 12, 21));
        day.setDayType(dayType);
        day.setStatus(status);
        day.setInTime(inTime == null ? null : LocalDateTime.of(2026, 12, 21, 9, 0));
        day.setLeaveDays(leaveDays == null ? null : new BigDecimal(leaveDays));
        day.setLateMinutes(0);
        day.setLateCount(0);
        day.setEarlyMinutes(0);
        day.setMissingCount(0);
        day.setOvertimeMinutes(0);
        day.setRemark(remark);
        return day;
    }

    @Test
    void halfDayLeaveCountsHalfAttendanceAndFullLeaveCountsLeaveOnly() {
        // AM half-day leave but employee never showed up for the worked half -> no worked attendance credited.
        HrAttendanceDay halfDayNoClock = day(HrAttendanceDay.TYPE_WORKDAY, HrAttendanceDay.STATUS_MISSING,
                null, "0.5", "半天事假");
        halfDayNoClock.setMissingCount(2);
        HrAttendanceDay halfDayWithClock = day(HrAttendanceDay.TYPE_WORKDAY, HrAttendanceDay.STATUS_NORMAL,
                "09:00", "0.5", "半天事假");
        HrAttendanceDay fullDayLeave = day(HrAttendanceDay.TYPE_LEAVE, HrAttendanceDay.STATUS_LEAVE,
                null, "1", "事假");
        HrAttendanceDay normal = day(HrAttendanceDay.TYPE_WORKDAY, HrAttendanceDay.STATUS_NORMAL,
                "09:00", null, null);
        HrAttendanceDay late = day(HrAttendanceDay.TYPE_WORKDAY, HrAttendanceDay.STATUS_LATE,
                "09:30", null, null);
        late.setLateMinutes(25);
        late.setLateCount(1);

        when(dayService.days(eq(7L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(halfDayNoClock, halfDayWithClock, fullDayLeave, normal, late));

        AttendanceReportService.MonthlyStat stat =
                service.monthlyStatIfPresent(7L, YearMonth.of(2026, 12));

        assertThat(stat).isNotNull();
        assertThat(stat.shouldDays()).isEqualTo(5);
        // 0 (half leave no-show) + 0.5 + 0 (full leave) + 1 + 1
        assertThat(stat.actualDays()).isEqualByComparingTo("2.50");
        assertThat(stat.leaveDays()).isEqualByComparingTo("2.00");
        assertThat(stat.lateCount()).isEqualTo(1);
        assertThat(stat.lateMinutes()).isEqualTo(25);
    }

    @Test
    void approvedOutingWithoutClockInCountsAsActualAttendance() {
        HrAttendanceDay outing = day(HrAttendanceDay.TYPE_WORKDAY, HrAttendanceDay.STATUS_LATE,
                null, null, "外出");
        outing.setLateMinutes(10);
        outing.setLateCount(1);
        when(dayService.days(eq(7L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(outing));

        AttendanceReportService.MonthlyStat stat =
                service.monthlyStatIfPresent(7L, YearMonth.of(2026, 12));

        assertThat(stat).isNotNull();
        assertThat(stat.shouldDays()).isEqualTo(1);
        assertThat(stat.actualDays()).isEqualByComparingTo("1.00");
        assertThat(stat.lateCount()).isEqualTo(1);
    }
}
