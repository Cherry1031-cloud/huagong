package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceDayView;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceReportRow;
import com.huagong.erp.platform.performance.attendance.dto.MineSummaryView;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceDay;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.entity.HrShift;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceDayMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AttendanceReportService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final HrAttendanceDayMapper dayMapper;
    private final SysUserMapper userMapper;
    private final AttendanceDayService dayService;
    private final AttendanceGroupService groupService;
    private final ShiftService shiftService;

    public PageResult<AttendanceReportRow> report(String period, String keyword, Long userId,
                                                  long current, long size) {
        YearMonth month = parseMonth(period);
        String periodText = month.toString();
        List<SysUser> users = listUsers(keyword, userId);
        long total = users.size();
        int from = (int) Math.max(0, (current - 1) * size);
        if (from >= users.size()) {
            return new PageResult<>(List.of(), total, current, size);
        }
        int to = (int) Math.min(users.size(), from + size);
        List<AttendanceReportRow> rows = users.subList(from, to).stream()
                .map(user -> rowFor(user, month, periodText))
                .toList();
        return new PageResult<>(rows, total, current, size);
    }

    public List<AttendanceDayView> detail(Long userId, String period) {
        YearMonth month = parseMonth(period);
        ensureMonth(userId, month);
        return dayViews(userId, month);
    }

    public MineSummaryView mineSummary(Long userId, String period) {
        YearMonth month = parseMonth(period);
        String periodText = month.toString();
        MonthlyStat stat = monthlyStat(userId, month);
        return new MineSummaryView(periodText, stat.shouldDays(), stat.actualDays(), stat.lateCount(),
                stat.lateMinutes(), stat.earlyCount(), stat.earlyMinutes(), stat.missingCount(),
                stat.absentDays(), stat.leaveDays(), stat.overtimeHours());
    }

    /** Monthly attendance statistics derived from the daily settlement engine. */
    public record MonthlyStat(
            int shouldDays,
            BigDecimal actualDays,
            int lateCount,
            int lateMinutes,
            int earlyCount,
            int earlyMinutes,
            int missingCount,
            int absentDays,
            BigDecimal leaveDays,
            BigDecimal overtimeHours
    ) {
    }

    /** Recalculates the month when no day rows exist yet, then aggregates. */
    public MonthlyStat monthlyStat(Long userId, YearMonth month) {
        ensureMonth(userId, month);
        return monthlyStatIfPresent(userId, month);
    }

    /** Aggregates existing day rows only; returns null when the employee has no day data. */
    public MonthlyStat monthlyStatIfPresent(Long userId, YearMonth month) {
        List<HrAttendanceDay> days = daysOf(userId, month);
        if (days.isEmpty()) {
            return null;
        }
        Totals totals = aggregate(days);
        return new MonthlyStat(totals.shouldDays(), totals.actualDays(), totals.lateCount(),
                totals.lateMinutes(), totals.earlyCount(), totals.earlyMinutes(), totals.missingCount(),
                totals.absentDays(), totals.leaveDays(), totals.overtimeHours());
    }

    public List<AttendanceDayView> mineCalendar(Long userId, String period) {
        YearMonth month = parseMonth(period);
        ensureMonth(userId, month);
        return dayViews(userId, month);
    }

    public int recalculateAll(String period, Long userId) {
        YearMonth month = parseMonth(period);
        List<SysUser> users = listUsers(null, userId);
        int count = 0;
        for (SysUser user : users) {
            count += dayService.recalculateMonth(user.getId(), month.toString());
        }
        return count;
    }

    private AttendanceReportRow rowFor(SysUser user, YearMonth month, String periodText) {
        ensureMonth(user.getId(), month);
        List<HrAttendanceDay> days = daysOf(user.getId(), month);
        Totals totals = aggregate(days);
        HrAttendanceGroup group = groupService.getUserGroup(user.getId());
        String shiftName = null;
        if (group.getShiftId() != null) {
            HrShift shift = shiftService.get(group.getShiftId());
            shiftName = shift == null ? null : shift.getName();
        }
        return new AttendanceReportRow(user.getId(), user.getUsername(), user.getRealName(),
                group.getName(), shiftName, totals.shouldDays(), totals.actualDays(), totals.lateCount(),
                totals.lateMinutes(), totals.earlyCount(), totals.earlyMinutes(), totals.missingCount(),
                totals.absentDays(), totals.leaveDays(), totals.overtimeHours());
    }

    private record Totals(
            int shouldDays,
            BigDecimal actualDays,
            int lateCount,
            int lateMinutes,
            int earlyCount,
            int earlyMinutes,
            int missingCount,
            int absentDays,
            BigDecimal leaveDays,
            BigDecimal overtimeHours
    ) {
    }

    /**
     * Aggregates day rows: full-day leave counts as leave only, half-day leave
     * counts 0.5 attendance + 0.5 leave, and worked days need a clock-in or an
     * approved outing/trip to count as actual attendance.
     */
    private Totals aggregate(List<HrAttendanceDay> days) {
        int should = 0;
        BigDecimal actual = ZERO;
        int lateCount = 0;
        int lateMinutes = 0;
        int earlyCount = 0;
        int earlyMinutes = 0;
        int missing = 0;
        int absent = 0;
        int overtimeMinutes = 0;
        BigDecimal leaveDays = ZERO;
        for (HrAttendanceDay day : days) {
            boolean work = HrAttendanceDay.TYPE_WORKDAY.equals(day.getDayType())
                    || HrAttendanceDay.TYPE_LEAVE.equals(day.getDayType());
            if (work) {
                should++;
            }
            if (work && HrAttendanceDay.STATUS_ABSENT.equals(day.getStatus())) {
                absent++;
            }
            if (work && !HrAttendanceDay.STATUS_LEAVE.equals(day.getStatus())
                    && !HrAttendanceDay.STATUS_ABSENT.equals(day.getStatus())) {
                BigDecimal leave = day.getLeaveDays() == null ? ZERO : day.getLeaveDays();
                if (leave.compareTo(ZERO) > 0 && leave.compareTo(BigDecimal.ONE) < 0) {
                    // Half-day leave credits worked half only when the employee actually attended that half.
                    boolean attended = day.getInTime() != null || day.getOutTime() != null
                            || "出差".equals(day.getRemark()) || "外出".equals(day.getRemark());
                    if (attended) {
                        actual = actual.add(BigDecimal.ONE.subtract(leave).max(ZERO));
                    }
                } else {
                    boolean excused = "出差".equals(day.getRemark()) || "外出".equals(day.getRemark());
                    if (day.getInTime() != null || excused) {
                        actual = actual.add(BigDecimal.ONE);
                    }
                }
            }
            int dayLateMinutes = day.getLateMinutes() == null ? 0 : day.getLateMinutes();
            if (dayLateMinutes > 0) {
                int dayLateCount = day.getLateCount() == null ? 0 : day.getLateCount();
                lateCount += dayLateCount > 0 ? dayLateCount : 1;
                lateMinutes += dayLateMinutes;
            }
            if (day.getEarlyMinutes() != null && day.getEarlyMinutes() > 0) {
                earlyCount++;
                earlyMinutes += day.getEarlyMinutes();
            }
            if (day.getMissingCount() != null) {
                missing += day.getMissingCount();
            }
            if (day.getLeaveDays() != null) {
                leaveDays = leaveDays.add(day.getLeaveDays());
            }
            if (day.getOvertimeMinutes() != null) {
                overtimeMinutes += day.getOvertimeMinutes();
            }
        }
        return new Totals(should, actual.setScale(2, RoundingMode.HALF_UP), lateCount, lateMinutes,
                earlyCount, earlyMinutes, missing, absent, leaveDays.setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(overtimeMinutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
    }

    private void ensureMonth(Long userId, YearMonth month) {
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        LocalDate today = LocalDate.now();
        if (end.isAfter(today)) {
            end = today;
        }
        if (start.isAfter(end)) {
            return;
        }
        Long count = dayMapper.selectCount(Wrappers.<HrAttendanceDay>lambdaQuery()
                .eq(HrAttendanceDay::getUserId, userId)
                .between(HrAttendanceDay::getWorkDate, start, end));
        long expected = ChronoUnit.DAYS.between(start, end) + 1;
        if (count == null || count < expected) {
            dayService.recalculateMonth(userId, month.toString());
        }
    }

    private List<HrAttendanceDay> daysOf(Long userId, YearMonth month) {
        return dayService.days(userId, month.atDay(1), month.atEndOfMonth());
    }

    private List<AttendanceDayView> dayViews(Long userId, YearMonth month) {
        return daysOf(userId, month).stream().map(day -> new AttendanceDayView(
                day.getWorkDate(), day.getDayType(), day.getStatus(), day.getInTime(), day.getOutTime(),
                nz(day.getLateMinutes()), nz(day.getEarlyMinutes()), nz(day.getWorkMinutes()),
                nz(day.getOvertimeMinutes()), nz(day.getMissingCount()),
                day.getLeaveDays() == null ? ZERO : day.getLeaveDays(), day.getRemark(),
                day.getManualOverride() == null ? 0 : day.getManualOverride())).toList();
    }

    private List<SysUser> listUsers(String keyword, Long userId) {
        var wrapper = Wrappers.<SysUser>lambdaQuery().eq(SysUser::getStatus, 1);
        if (userId != null) {
            wrapper.eq(SysUser::getId, userId);
        }
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getUsername, value).or().like(SysUser::getRealName, value));
        }
        wrapper.orderByAsc(SysUser::getId);
        return userMapper.selectList(wrapper);
    }

    private static YearMonth parseMonth(String period) {
        try {
            return StringUtils.hasText(period) ? YearMonth.parse(period) : YearMonth.now();
        } catch (Exception ex) {
            throw BizException.badRequest("月份格式应为 YYYY-MM");
        }
    }

    private static int nz(Integer value) {
        return value == null ? 0 : value;
    }
}
