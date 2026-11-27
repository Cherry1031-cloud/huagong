package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendance;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceClockMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceMapper;
import com.huagong.erp.platform.performance.leave.entity.HrLeaveRequest;
import com.huagong.erp.platform.performance.leave.mapper.HrLeaveRequestMapper;
import com.huagong.erp.platform.performance.leave.service.LeaveService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Aggregates mobile clock records and approved leave into the monthly
 * hr_attendance row consumed by payroll generation.
 */
@Service
@RequiredArgsConstructor
public class AttendanceAggregateService {

    private final HrAttendanceClockMapper clockMapper;
    private final HrAttendanceMapper attendanceMapper;
    private final HrLeaveRequestMapper leaveRequestMapper;
    private final AttendanceSettingService settingService;
    private final LeaveService leaveService;

    @Transactional
    public int aggregate(String period, Long userId) {
        YearMonth month;
        try {
            month = YearMonth.parse(period);
        } catch (Exception ex) {
            throw BizException.badRequest("月份格式应为 YYYY-MM");
        }
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();

        List<HrAttendanceClock> clocks = clockMapper.selectList(
                Wrappers.<HrAttendanceClock>lambdaQuery()
                        .between(HrAttendanceClock::getWorkDate, start, end));
        List<HrLeaveRequest> leaves = leaveRequestMapper.selectList(
                Wrappers.<HrLeaveRequest>lambdaQuery()
                        .eq(HrLeaveRequest::getStatus, HrLeaveRequest.APPROVED)
                        .le(HrLeaveRequest::getStartDate, end)
                        .ge(HrLeaveRequest::getEndDate, start));

        Set<Long> userIds = new HashSet<>();
        clocks.forEach(item -> userIds.add(item.getUserId()));
        leaves.forEach(item -> userIds.add(item.getUserId()));
        if (userId != null) {
            userIds.retainAll(Set.of(userId));
            if (!userIds.contains(userId)) {
                userIds.add(userId);
            }
        }

        int workdays = workdays(start, end);
        int changed = 0;
        for (Long target : userIds) {
            List<HrAttendanceClock> userClocks = clocks.stream()
                    .filter(item -> target.equals(item.getUserId())).toList();
            Set<LocalDate> attendedDates = new HashSet<>();
            int lateCount = 0;
            for (HrAttendanceClock clock : userClocks) {
                if (HrAttendanceClock.IN.equals(clock.getClockType())) {
                    attendedDates.add(clock.getWorkDate());
                    if (HrAttendanceClock.STATUS_LATE.equals(clock.getStatus())) {
                        lateCount++;
                    }
                }
            }
            BigDecimal leaveDays = leaveService.approvedDaysInMonth(target, month.getYear(), month.getMonthValue());
            BigDecimal attendanceDays = BigDecimal.valueOf(attendedDates.size())
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal absent = BigDecimal.valueOf(workdays)
                    .subtract(attendanceDays)
                    .subtract(leaveDays)
                    .max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);

            HrAttendance attendance = attendanceMapper.selectOne(
                    Wrappers.<HrAttendance>lambdaQuery()
                            .eq(HrAttendance::getUserId, target)
                            .eq(HrAttendance::getPeriod, period)
                            .last("limit 1"));
            if (attendance == null) {
                attendance = new HrAttendance();
                attendance.setUserId(target);
                attendance.setPeriod(period);
                attendance.setOvertimeHours(BigDecimal.ZERO);
                attendance.setRemark("按打卡汇总");
            }
            attendance.setStandardDays(BigDecimal.valueOf(workdays)
                    .setScale(2, RoundingMode.HALF_UP));
            attendance.setAttendanceDays(attendanceDays);
            attendance.setLeaveDays(leaveDays);
            attendance.setAbsentDays(absent);
            attendance.setLateCount(lateCount);
            if (attendance.getId() == null) {
                attendanceMapper.insert(attendance);
            } else {
                attendanceMapper.updateById(attendance);
            }
            changed++;
        }
        return changed;
    }

    private int workdays(LocalDate start, LocalDate end) {
        int days = 0;
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            if (settingService.isWorkday(date)) {
                days++;
            }
        }
        return days;
    }
}
