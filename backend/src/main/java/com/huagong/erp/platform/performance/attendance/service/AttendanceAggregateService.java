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
    private final AttendanceDayService dayService;

    @Transactional
    public int aggregate(String period, Long userId) {
        YearMonth month = parseMonth(period);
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
            // Explicit aggregate action always recomputes complete daily rows first.
            dayService.recalculateMonth(target, period);
            HrAttendance row = toAttendance(target, month);
            if (row == null) {
                continue;
            }
            row.setRemark("按日结算汇总");
            HrAttendance stored = findStored(period, target);
            if (stored == null) {
                attendanceMapper.insert(row);
            } else {
                row.setId(stored.getId());
                attendanceMapper.updateById(row);
            }
            changed++;
        }
        return changed;
    }

    /**
     * Effective monthly attendance for payroll: for employees on daily clock-in
     * (or previously aggregated from day settlement), backfill missing day rows
     * so zero-punch days count as absent. Employees with no punches who have a
     * manually maintained monthly row (or none at all) keep the manual/default
     * fallback in PayrollService.
     */
    public HrAttendance effectiveAttendance(String period, Long userId) {
        YearMonth month = parseMonth(period);
        HrAttendance stored = findStored(period, userId);
        boolean hasClocks = clockMapper.selectCount(Wrappers.<HrAttendanceClock>lambdaQuery()
                .eq(HrAttendanceClock::getUserId, userId)
                .between(HrAttendanceClock::getWorkDate, month.atDay(1), month.atEndOfMonth())) > 0;
        boolean dayBased = hasClocks || (stored != null && "按日结算汇总".equals(stored.getRemark()));
        if (!dayBased) {
            return null;
        }
        dayService.recalculateMonth(userId, month.toString());
        return toAttendance(userId, month);
    }

    private HrAttendance toAttendance(Long userId, YearMonth month) {
        List<HrAttendanceDay> days = dayService.days(userId, month.atDay(1), month.atEndOfMonth());
        if (days.isEmpty()) {
            return null;
        }
        AttendanceReportService.MonthlyStat stat = reportService.monthlyStatIfPresent(userId, month);
        if (stat == null) {
            return null;
        }
        int fullWorkdays = dayService.fullMonthWorkdays(userId, month);
        int standardDays = fullWorkdays > 0 ? fullWorkdays : stat.shouldDays();
        int standardDailyMinutes = dayService.standardDailyMinutes(userId);
        long absentMinutes = days.stream()
                .mapToLong(d -> d.getAbsentMinutes() == null ? 0 : Math.max(0, d.getAbsentMinutes()))
                .sum();
        BigDecimal absentDays = standardDailyMinutes > 0
                ? BigDecimal.valueOf(absentMinutes)
                        .divide(BigDecimal.valueOf(standardDailyMinutes), 2, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(stat.absentDays());

        HrAttendance attendance = new HrAttendance();
        attendance.setUserId(userId);
        attendance.setPeriod(month.toString());
        attendance.setStandardDays(BigDecimal.valueOf(standardDays).setScale(2, RoundingMode.HALF_UP));
        attendance.setAttendanceDays(stat.actualDays().setScale(2, RoundingMode.HALF_UP));
        attendance.setLeaveDays(stat.leaveDays());
        attendance.setAbsentDays(absentDays);
        attendance.setOvertimeHours(stat.overtimeHours());
        attendance.setLateCount(stat.lateCount());
        attendance.setLateMinutes(stat.lateMinutes());
        attendance.setRemark("按日结算汇总");
        return attendance;
    }

    private HrAttendance findStored(String period, Long userId) {
        return attendanceMapper.selectOne(Wrappers.<HrAttendance>lambdaQuery()
                .eq(HrAttendance::getUserId, userId)
                .eq(HrAttendance::getPeriod, period)
                .last("limit 1"));
    }

    private static YearMonth parseMonth(String period) {
        try {
            return YearMonth.parse(period);
        } catch (Exception ex) {
            throw BizException.badRequest("月份格式应为 YYYY-MM");
        }
    }
}
