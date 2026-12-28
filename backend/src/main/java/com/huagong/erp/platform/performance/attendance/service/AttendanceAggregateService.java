package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendance;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceDay;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceClockMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceDayMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Bridges the daily settlement results ({@code hr_attendance_day}) into the
 * monthly {@code hr_attendance} row consumed by payroll generation and the
 * KPI "absent days" metric.
 */
@Service
@RequiredArgsConstructor
public class AttendanceAggregateService {

    private final HrAttendanceDayMapper dayMapper;
    private final HrAttendanceClockMapper clockMapper;
    private final HrAttendanceMapper attendanceMapper;
    private final AttendanceReportService reportService;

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

        Set<Long> userIds = new LinkedHashSet<>();
        List<HrAttendanceDay> dayRows = dayMapper.selectList(Wrappers.<HrAttendanceDay>lambdaQuery()
                .select(HrAttendanceDay::getUserId)
                .between(HrAttendanceDay::getWorkDate, start, end));
        dayRows.forEach(item -> userIds.add(item.getUserId()));
        List<HrAttendanceClock> clocks = clockMapper.selectList(Wrappers.<HrAttendanceClock>lambdaQuery()
                .select(HrAttendanceClock::getUserId)
                .between(HrAttendanceClock::getWorkDate, start, end));
        clocks.forEach(item -> userIds.add(item.getUserId()));
        if (userId != null) {
            userIds.clear();
            userIds.add(userId);
        }

        int changed = 0;
        for (Long target : userIds) {
            AttendanceReportService.MonthlyStat stat = reportService.monthlyStat(target, month);
            if (stat == null) {
                continue;
            }
            HrAttendance attendance = attendanceMapper.selectOne(
                    Wrappers.<HrAttendance>lambdaQuery()
                            .eq(HrAttendance::getUserId, target)
                            .eq(HrAttendance::getPeriod, period)
                            .last("limit 1"));
            if (attendance == null) {
                attendance = new HrAttendance();
                attendance.setUserId(target);
                attendance.setPeriod(period);
            }
            attendance.setStandardDays(BigDecimal.valueOf(stat.shouldDays())
                    .setScale(2, RoundingMode.HALF_UP));
            attendance.setAttendanceDays(stat.actualDays().setScale(2, RoundingMode.HALF_UP));
            attendance.setLeaveDays(stat.leaveDays());
            attendance.setAbsentDays(BigDecimal.valueOf(stat.absentDays())
                    .setScale(2, RoundingMode.HALF_UP));
            attendance.setOvertimeHours(stat.overtimeHours());
            attendance.setLateCount(stat.lateCount());
            attendance.setLateMinutes(stat.lateMinutes());
            attendance.setRemark("按日结算汇总");
            if (attendance.getId() == null) {
                attendanceMapper.insert(attendance);
            } else {
                attendanceMapper.updateById(attendance);
            }
            changed++;
        }
        return changed;
    }

    /**
     * Effective monthly attendance for payroll: prefers fresh day-settlement data when the
     * employee has day rows in that month, otherwise falls back to the stored/manual row.
     */
    public HrAttendance effectiveAttendance(String period, Long userId) {
        YearMonth month;
        try {
            month = YearMonth.parse(period);
        } catch (Exception ex) {
            return null;
        }
        AttendanceReportService.MonthlyStat stat = reportService.monthlyStatIfPresent(userId, month);
        if (stat == null) {
            return null;
        }
        HrAttendance attendance = new HrAttendance();
        attendance.setUserId(userId);
        attendance.setPeriod(period);
        attendance.setStandardDays(BigDecimal.valueOf(stat.shouldDays()).setScale(2, RoundingMode.HALF_UP));
        attendance.setAttendanceDays(stat.actualDays().setScale(2, RoundingMode.HALF_UP));
        attendance.setLeaveDays(stat.leaveDays());
        attendance.setAbsentDays(BigDecimal.valueOf(stat.absentDays()).setScale(2, RoundingMode.HALF_UP));
        attendance.setOvertimeHours(stat.overtimeHours());
        attendance.setLateCount(stat.lateCount());
        attendance.setLateMinutes(stat.lateMinutes());
        attendance.setRemark("按日结算汇总");
        return attendance;
    }
}
