package com.huagong.erp.platform.performance.attendance;

import com.huagong.erp.platform.hr.employee.entity.HrEmployee;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
import com.huagong.erp.platform.performance.attendance.dto.ShiftSegment;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceApply;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceDay;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceApplyMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceClockMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceDayMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrHolidayMapper;
import com.huagong.erp.platform.performance.attendance.service.AttendanceDayService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceGroupService;
import com.huagong.erp.platform.performance.attendance.service.ShiftRule;
import com.huagong.erp.platform.performance.attendance.service.ShiftService;
import com.huagong.erp.platform.performance.leave.entity.HrLeaveRequest;
import com.huagong.erp.platform.performance.leave.mapper.HrLeaveRequestMapper;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pure unit tests for the daily attendance evaluation fixes:
 * late/early minutes start after grace, each late segment counts separately,
 * approved outing keeps late status, pre-hire dates are excluded and half-day
 * leave does not mark missing clocks.
 */
@ExtendWith(MockitoExtension.class)
class AttendanceDayServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long GROUP_ID = 1L;
    private static final Long SHIFT_ID = 10L;
    /** Monday in the past (relative to the test run date), avoids "today" partial-day logic. */
    private static final LocalDate WORKDAY = LocalDate.of(2026, 12, 21);

    @Mock
    private HrAttendanceDayMapper dayMapper;
    @Mock
    private HrAttendanceClockMapper clockMapper;
    @Mock
    private HrAttendanceApplyMapper applyMapper;
    @Mock
    private HrLeaveRequestMapper leaveRequestMapper;
    @Mock
    private HrHolidayMapper holidayMapper;
    @Mock
    private SysUserMapper userMapper;
    @Mock
    private HrEmployeeMapper employeeMapper;
    @Mock
    private AttendanceGroupService groupService;
    @Mock
    private ShiftService shiftService;

    @InjectMocks
    private AttendanceDayService service;

    private HrAttendanceGroup group;

    @BeforeEach
    void setUp() {
        group = new HrAttendanceGroup();
        group.setId(GROUP_ID);
        group.setName("默认考勤组");
        group.setShiftId(SHIFT_ID);
        group.setLateGraceMinutes(5);
        group.setEarlyGraceMinutes(5);
        group.setOvertimeEnabled(false);

        lenient().when(groupService.getUserGroup(USER_ID)).thenReturn(group);
        lenient().when(employeeMapper.selectOne(any())).thenReturn(null);
        lenient().when(holidayMapper.selectOne(any())).thenReturn(null);
        lenient().when(leaveRequestMapper.selectList(any())).thenReturn(List.of());
        lenient().when(applyMapper.selectList(any())).thenReturn(List.of());
        lenient().when(clockMapper.selectList(any())).thenReturn(List.of());
    }

    private void useSingleShift() {
        ShiftRule rule = new ShiftRule(SHIFT_ID, "FIXED",
                List.of(new ShiftSegment("09:00", "18:00")), 0, 0, Set.of(1, 2, 3, 4, 5));
        lenient().when(shiftService.rule(SHIFT_ID)).thenReturn(rule);
    }

    private static HrAttendanceClock clock(LocalDate date, int slot, String type, String time) {
        HrAttendanceClock clock = new HrAttendanceClock();
        clock.setUserId(USER_ID);
        clock.setWorkDate(date);
        clock.setSlotNo(slot);
        clock.setClockType(type);
        clock.setClockTime(LocalDateTime.of(date, LocalTime.parse(time)));
        return clock;
    }

    @Test
    void lateMinutesStartAfterGracePeriod() {
        useSingleShift();
        when(clockMapper.selectList(any())).thenReturn(List.of(
                clock(WORKDAY, 1, HrAttendanceClock.IN, "09:20"),
                clock(WORKDAY, 1, HrAttendanceClock.OUT, "18:00")));

        HrAttendanceDay day = service.calculate(USER_ID, WORKDAY, false);

        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_LATE);
        // 09:00 + 5 min grace = 09:05, 09:20 -> 15 late minutes (not 20).
        assertThat(day.getLateMinutes()).isEqualTo(15);
        assertThat(day.getLateCount()).isEqualTo(1);
        assertThat(day.getMissingCount()).isZero();
        assertThat(day.getEarlyMinutes()).isZero();
    }

    @Test
    void countsEachLateSegmentSeparately() {
        ShiftRule rule = new ShiftRule(SHIFT_ID, "FIXED",
                List.of(new ShiftSegment("09:00", "12:00"), new ShiftSegment("13:00", "18:00")),
                0, 0, Set.of(1, 2, 3, 4, 5));
        when(shiftService.rule(SHIFT_ID)).thenReturn(rule);
        when(clockMapper.selectList(any())).thenReturn(List.of(
                clock(WORKDAY, 1, HrAttendanceClock.IN, "09:10"),
                clock(WORKDAY, 1, HrAttendanceClock.OUT, "12:00"),
                clock(WORKDAY, 2, HrAttendanceClock.IN, "13:20"),
                clock(WORKDAY, 2, HrAttendanceClock.OUT, "18:00")));

        HrAttendanceDay day = service.calculate(USER_ID, WORKDAY, false);

        // Segment 1: 09:05 -> 5 min; Segment 2: 13:05 -> 15 min.
        assertThat(day.getLateCount()).isEqualTo(2);
        assertThat(day.getLateMinutes()).isEqualTo(20);
        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_LATE);
    }

    @Test
    void earlyMinutesStartBeforeShiftEndMinusGrace() {
        useSingleShift();
        when(clockMapper.selectList(any())).thenReturn(List.of(
                clock(WORKDAY, 1, HrAttendanceClock.IN, "09:00"),
                clock(WORKDAY, 1, HrAttendanceClock.OUT, "17:50")));

        HrAttendanceDay day = service.calculate(USER_ID, WORKDAY, false);

        // 18:00 - 5 min grace = 17:55, 17:50 -> 5 early minutes.
        assertThat(day.getEarlyMinutes()).isEqualTo(5);
        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_EARLY);
    }

    @Test
    void approvedOutingClearsMissingButKeepsLateStatus() {
        useSingleShift();
        HrAttendanceApply outing = new HrAttendanceApply();
        outing.setApplyType(HrAttendanceApply.TYPE_OUTING);
        outing.setStatus(HrAttendanceApply.APPROVED);
        when(applyMapper.selectList(any())).thenReturn(List.of(outing));
        // Only clock-in, no clock-out: outing exempts the missing out punch.
        when(clockMapper.selectList(any())).thenReturn(List.of(
                clock(WORKDAY, 1, HrAttendanceClock.IN, "09:20")));

        HrAttendanceDay day = service.calculate(USER_ID, WORKDAY, false);

        assertThat(day.getMissingCount()).isZero();
        assertThat(day.getLateMinutes()).isEqualTo(15);
        assertThat(day.getLateCount()).isEqualTo(1);
        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_LATE);
        assertThat(day.getRemark()).isEqualTo("外出");
    }

    @Test
    void datesBeforeHireDateAreExcludedFromAttendance() {
        useSingleShift();
        HrEmployee employee = new HrEmployee();
        employee.setUserId(USER_ID);
        employee.setHireDate(LocalDate.of(2026, 12, 25));
        when(employeeMapper.selectOne(any())).thenReturn(employee);

        HrAttendanceDay day = service.calculate(USER_ID, WORKDAY, false);

        assertThat(day.getDayType()).isEqualTo(HrAttendanceDay.TYPE_REST);
        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_NORMAL);
        assertThat(day.getRemark()).isEqualTo("入职前");
        assertThat(day.getLateCount()).isZero();
        assertThat(day.getAbsentMinutes()).isZero();
        verify(clockMapper, never()).selectList(any());
    }

    @Test
    void halfDayAmLeaveWithAfternoonPunchesIsNormal() {
        useSingleShift();
        when(leaveRequestMapper.selectList(any())).thenReturn(List.of(halfLeave("AM", "事假")));
        when(clockMapper.selectList(any())).thenReturn(List.of(
                clock(WORKDAY, 1, HrAttendanceClock.IN, "13:30"),
                clock(WORKDAY, 1, HrAttendanceClock.OUT, "18:00")));

        HrAttendanceDay day = service.calculate(USER_ID, WORKDAY, false);

        assertThat(day.getLeaveDays()).isEqualByComparingTo("0.5");
        assertThat(day.getLateMinutes()).isZero();
        assertThat(day.getLateCount()).isZero();
        assertThat(day.getEarlyMinutes()).isZero();
        assertThat(day.getMissingCount()).isZero();
        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_NORMAL);
        assertThat(day.getRemark()).isEqualTo("半天事假");
    }

    @Test
    void halfDayAmLeaveWithoutAfternoonPunchesMarksMissingHalfDay() {
        useSingleShift();
        when(leaveRequestMapper.selectList(any())).thenReturn(List.of(halfLeave("AM", "事假")));

        HrAttendanceDay day = service.calculate(USER_ID, WORKDAY, false);

        assertThat(day.getLeaveDays()).isEqualByComparingTo("0.5");
        assertThat(day.getMissingCount()).isGreaterThan(0);
        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_MISSING);
        assertThat(day.getAbsentMinutes()).isEqualTo(270);
    }

    @Test
    void halfDayPmLeaveClockOutAtAfternoonBoundaryIsNotEarly() {
        useSingleShift();
        when(leaveRequestMapper.selectList(any())).thenReturn(List.of(halfLeave("PM", "年假")));
        when(clockMapper.selectList(any())).thenReturn(List.of(
                clock(WORKDAY, 1, HrAttendanceClock.IN, "09:00"),
                clock(WORKDAY, 1, HrAttendanceClock.OUT, "13:30")));

        HrAttendanceDay day = service.calculate(USER_ID, WORKDAY, false);

        assertThat(day.getLateMinutes()).isZero();
        assertThat(day.getEarlyMinutes()).isZero();
        assertThat(day.getMissingCount()).isZero();
        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_NORMAL);
    }

    @Test
    void pastRestDayIsNeverCountedAsAbsentOrMissing() {
        useSingleShift();
        LocalDate saturday = LocalDate.of(2026, 12, 19);

        HrAttendanceDay day = service.calculate(USER_ID, saturday, false);

        assertThat(day.getDayType()).isEqualTo(HrAttendanceDay.TYPE_REST);
        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_NORMAL);
        assertThat(day.getMissingCount()).isZero();
        assertThat(day.getAbsentMinutes()).isZero();
    }

    @Test
    void overnightClockOutIsOvertimeNotEarlyLeave() {
        useSingleShift();
        group.setOvertimeEnabled(true);
        group.setOvertimeThresholdMinutes(30);
        HrAttendanceClock overnightOut = clock(WORKDAY, 1, HrAttendanceClock.OUT, "01:00");
        overnightOut.setClockTime(LocalDateTime.of(WORKDAY.plusDays(1), LocalTime.of(1, 0)));
        when(clockMapper.selectList(any())).thenReturn(List.of(
                clock(WORKDAY, 1, HrAttendanceClock.IN, "09:00"), overnightOut));

        HrAttendanceDay day = service.calculate(USER_ID, WORKDAY, false);

        assertThat(day.getEarlyMinutes()).isZero();
        assertThat(day.getStatus()).isEqualTo(HrAttendanceDay.STATUS_NORMAL);
        assertThat(day.getOvertimeMinutes()).isEqualTo(420);
    }

    private static HrLeaveRequest halfLeave(String halfDay, String typeName) {
        HrLeaveRequest leave = new HrLeaveRequest();
        leave.setUserId(USER_ID);
        leave.setStatus(HrLeaveRequest.APPROVED);
        leave.setTypeName(typeName);
        leave.setHalfDay(halfDay);
        return leave;
    }
}
