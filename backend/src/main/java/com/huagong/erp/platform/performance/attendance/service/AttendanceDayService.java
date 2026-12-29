package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceApply;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceDay;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.entity.HrHoliday;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceApplyMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceClockMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceDayMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrHolidayMapper;
import com.huagong.erp.platform.performance.leave.entity.HrLeaveRequest;
import com.huagong.erp.platform.performance.leave.mapper.HrLeaveRequestMapper;
import com.huagong.erp.platform.hr.employee.entity.HrEmployee;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;

/**
 * Evaluates clock records, approved leave and approved attendance applications
 * into one hr_attendance_day row per employee per day (DingTalk-style rules:
 * multi-slot shifts, flex windows, grace periods, missing clock, overtime).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceDayService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final HrAttendanceDayMapper dayMapper;
    private final HrAttendanceClockMapper clockMapper;
    private final HrAttendanceApplyMapper applyMapper;
    private final HrLeaveRequestMapper leaveRequestMapper;
    private final HrHolidayMapper holidayMapper;
    private final SysUserMapper userMapper;
    private final HrEmployeeMapper employeeMapper;
    private final AttendanceGroupService groupService;
    private final ShiftService shiftService;

    public HrAttendanceDay calculate(Long userId, LocalDate date, boolean save) {
        return calculateInternal(userId, date, save, false);
    }

    private HrAttendanceDay calculateInternal(Long userId, LocalDate date, boolean save, boolean ignoreOverride) {
        if (!ignoreOverride) {
            HrAttendanceDay manual = dayMapper.selectOne(Wrappers.<HrAttendanceDay>lambdaQuery()
                    .eq(HrAttendanceDay::getUserId, userId)
                    .eq(HrAttendanceDay::getWorkDate, date)
                    .last("limit 1"));
            if (manual != null && Integer.valueOf(1).equals(manual.getManualOverride())) {
                return manual;
            }
        }
        HrAttendanceGroup group = groupService.getUserGroup(userId);
        ShiftRule rule = shiftService.rule(group.getShiftId());

        // 入职前不参与考勤统计，避免月度补算把入职前工作日算成旷工。
        HrEmployee employee = employeeMapper.selectOne(Wrappers.<HrEmployee>lambdaQuery()
                .eq(HrEmployee::getUserId, userId)
                .last("limit 1"));
        if (employee != null && employee.getHireDate() != null && date.isBefore(employee.getHireDate())) {
            HrAttendanceDay preHire = baseDay(userId, date, group, rule, HrAttendanceDay.TYPE_REST);
            preHire.setStatus(HrAttendanceDay.STATUS_NORMAL);
            preHire.setRemark("入职前");
            return persist(preHire, save);
        }

        HrHoliday holiday = holidayMapper.selectOne(Wrappers.<HrHoliday>lambdaQuery()
                .eq(HrHoliday::getHolidayDate, date).last("limit 1"));
        boolean workday;
        String dayType;
        if (holiday != null) {
            workday = HrHoliday.WORKDAY.equals(holiday.getType());
            dayType = workday ? HrAttendanceDay.TYPE_WORKDAY : HrAttendanceDay.TYPE_HOLIDAY;
        } else {
            workday = rule.isWorkday(date.getDayOfWeek());
            dayType = workday ? HrAttendanceDay.TYPE_WORKDAY : HrAttendanceDay.TYPE_REST;
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        boolean isToday = date.equals(today);
        LocalTime nowTime = now.toLocalTime();

        BigDecimal leaveDays = ZERO;
        String leaveRemark = null;
        boolean amLeave = false;
        boolean pmLeave = false;
        if (workday) {
            List<HrLeaveRequest> leaves = leaveRequestMapper.selectList(
                    Wrappers.<HrLeaveRequest>lambdaQuery()
                            .eq(HrLeaveRequest::getUserId, userId)
                            .eq(HrLeaveRequest::getStatus, HrLeaveRequest.APPROVED)
                            .le(HrLeaveRequest::getStartDate, date)
                            .ge(HrLeaveRequest::getEndDate, date));
            for (HrLeaveRequest leave : leaves) {
                if ("AM".equalsIgnoreCase(leave.getHalfDay())) {
                    amLeave = true;
                    leaveDays = leaveDays.add(new BigDecimal("0.5"));
                } else if ("PM".equalsIgnoreCase(leave.getHalfDay())) {
                    pmLeave = true;
                    leaveDays = leaveDays.add(new BigDecimal("0.5"));
                } else {
                    leaveDays = leaveDays.add(BigDecimal.ONE);
                }
                leaveRemark = leave.getTypeName();
            }
            if (leaveDays.compareTo(BigDecimal.ONE) >= 0) {
                HrAttendanceDay leaveDay = baseDay(userId, date, group, rule, HrAttendanceDay.TYPE_LEAVE);
                leaveDay.setStatus(HrAttendanceDay.STATUS_LEAVE);
                leaveDay.setLeaveDays(leaveDays);
                leaveDay.setRemark(StringUtils.hasText(leaveRemark) ? leaveRemark : "请假");
                return persist(leaveDay, save);
            }
        }

        List<HrAttendanceClock> clocks = clockMapper.selectList(Wrappers.<HrAttendanceClock>lambdaQuery()
                .eq(HrAttendanceClock::getUserId, userId)
                .eq(HrAttendanceClock::getWorkDate, date)
                .orderByAsc(HrAttendanceClock::getSlotNo)
                .orderByAsc(HrAttendanceClock::getClockTime));

        List<HrAttendanceApply> applies = applyMapper.selectList(Wrappers.<HrAttendanceApply>lambdaQuery()
                .eq(HrAttendanceApply::getUserId, userId)
                .eq(HrAttendanceApply::getApplyDate, date)
                .eq(HrAttendanceApply::getStatus, HrAttendanceApply.APPROVED));
        boolean outing = false;
        boolean trip = false;
        int applyOvertime = 0;
        for (HrAttendanceApply apply : applies) {
            if (HrAttendanceApply.TYPE_OUTING.equals(apply.getApplyType())) {
                outing = true;
            } else if (HrAttendanceApply.TYPE_TRIP.equals(apply.getApplyType())) {
                trip = true;
            } else if (HrAttendanceApply.TYPE_OVERTIME.equals(apply.getApplyType())
                    && apply.getDuration() != null) {
                applyOvertime += apply.getDuration().multiply(BigDecimal.valueOf(60)).intValue();
            }
        }
        boolean excused = outing || trip;

        int graceLate = group.getLateGraceMinutes() == null ? 0 : group.getLateGraceMinutes();
        int graceEarly = group.getEarlyGraceMinutes() == null ? 0 : group.getEarlyGraceMinutes();
        int flexStart = rule.flexStartMinutes();
        int flexEnd = rule.flexEndMinutes();
        // 半天假按工时中点把班次切成上午/下午两半，只对未请假部分计迟到、早退和缺卡。
        LocalTime leaveBoundary = (amLeave || pmLeave) ? halfDayBoundary(rule) : null;

        int lateMinutes = 0;
        int lateCount = 0;
        int earlyMinutes = 0;
        int missing = 0;
        int workMinutes = 0;
        long weightedMissingMinutes = 0;
        LocalDateTime inTime = null;
        LocalDateTime outTime = null;

        for (int i = 0; i < rule.segmentCount(); i++) {
            int slot = i + 1;
            LocalTime segStart = rule.start(i);
            LocalTime segEnd = rule.end(i);

            LocalTime effStart = segStart;
            LocalTime effEnd = segEnd;
            if (amLeave && leaveBoundary != null && leaveBoundary.isAfter(segStart)) {
                effStart = leaveBoundary.isBefore(segEnd) ? leaveBoundary : segEnd;
            }
            if (pmLeave && leaveBoundary != null && leaveBoundary.isBefore(segEnd)) {
                effEnd = leaveBoundary.isAfter(segStart) ? leaveBoundary : segStart;
            }
            boolean uncovered = effEnd.isAfter(effStart);

            HrAttendanceClock in = find(clocks, slot, HrAttendanceClock.IN);
            HrAttendanceClock out = find(clocks, slot, HrAttendanceClock.OUT);

            if (in != null && (inTime == null || in.getClockTime().isBefore(inTime))) {
                inTime = in.getClockTime();
            }
            if (out != null && (outTime == null || out.getClockTime().isAfter(outTime))) {
                outTime = out.getClockTime();
            }
            if (in != null && out != null && out.getClockTime().isAfter(in.getClockTime())) {
                workMinutes += (int) Duration.between(in.getClockTime(), out.getClockTime()).toMinutes();
            }

            // 休息日不做迟到/早退/缺卡判定；半天假已覆盖的部分同样豁免。
            if (!workday || !uncovered) {
                continue;
            }

            int segMissing = 0;
            if (in != null) {
                if (!rule.free()) {
                    LocalTime latest = effStart.plusMinutes(flexStart + graceLate);
                    if (in.getClockTime().toLocalTime().isAfter(latest)) {
                        lateCount++;
                        lateMinutes += minutes(latest, in.getClockTime().toLocalTime());
                    }
                }
            } else if (!isToday || nowTime.isAfter(effStart.plusMinutes(flexStart + graceLate))) {
                segMissing++;
            }

            if (out != null) {
                if (!rule.free()) {
                    LocalDateTime earliestDt = LocalDateTime.of(date, effEnd.minusMinutes(flexEnd + graceEarly));
                    if (out.getClockTime().isBefore(earliestDt)) {
                        earlyMinutes += (int) Duration.between(out.getClockTime(), earliestDt).toMinutes();
                    }
                }
            } else if (!isToday || nowTime.isAfter(effEnd)) {
                segMissing++;
            }

            missing += segMissing;
            int segUncoveredMinutes = (int) Duration.between(effStart, effEnd).toMinutes();
            weightedMissingMinutes += (long) Math.round(segUncoveredMinutes * (segMissing / 2.0));
        }

        // 已批准外出/出差豁免缺卡，不抹掉已发生的迟到/早退。
        if (excused) {
            missing = 0;
            weightedMissingMinutes = 0;
        }

        int standardMinutes = standardMinutes(rule);
        boolean hasClock = inTime != null || outTime != null;
        String status;
        if (!workday) {
            status = HrAttendanceDay.STATUS_NORMAL;
        } else if (missing > 0 && !hasClock) {
            status = leaveDays.compareTo(ZERO) > 0 ? HrAttendanceDay.STATUS_MISSING : HrAttendanceDay.STATUS_ABSENT;
        } else if (missing > 0) {
            status = HrAttendanceDay.STATUS_MISSING;
        } else if (lateMinutes > 0 && earlyMinutes > 0) {
            status = HrAttendanceDay.STATUS_LATE_EARLY;
        } else if (lateMinutes > 0) {
            status = HrAttendanceDay.STATUS_LATE;
        } else if (earlyMinutes > 0) {
            status = HrAttendanceDay.STATUS_EARLY;
        } else {
            status = HrAttendanceDay.STATUS_NORMAL;
        }

        int overtime = 0;
        if (workday && !Boolean.FALSE.equals(group.getOvertimeEnabled()) && outTime != null) {
            int threshold = group.getOvertimeThresholdMinutes() == null ? 30 : group.getOvertimeThresholdMinutes();
            LocalTime lastEnd = rule.lastEnd();
            LocalDateTime lastEndDt = LocalDateTime.of(date, lastEnd);
            if (outTime.isAfter(lastEndDt.plusMinutes(threshold))) {
                overtime = (int) Duration.between(lastEndDt, outTime).toMinutes();
            }
        } else if (!workday && workMinutes > 0) {
            overtime = workMinutes;
        }
        overtime = Math.max(overtime, applyOvertime);

        int absentMinutes = 0;
        if (workday && HrAttendanceDay.STATUS_ABSENT.equals(status)) {
            absentMinutes = standardMinutes;
        } else if (workday && leaveDays.compareTo(ZERO) > 0 && missing > 0) {
            // 仅整天旷工和半天假未出勤的剩余半天折算工资扣减；普通漏打卡走补卡审批，不直接扣薪。
            absentMinutes = Math.min(standardMinutes, (int) weightedMissingMinutes);
        }

        HrAttendanceDay day = baseDay(userId, date, group, rule, dayType);
        day.setStatus(status);
        day.setInTime(inTime);
        day.setOutTime(outTime);
        day.setLateMinutes(lateMinutes);
        day.setLateCount(lateCount);
        day.setEarlyMinutes(earlyMinutes);
        day.setAbsentMinutes(absentMinutes);
        day.setWorkMinutes(workMinutes);
        day.setOvertimeMinutes(overtime);
        day.setMissingCount(missing);
        day.setLeaveDays(leaveDays);
        if (excused) {
            day.setRemark(trip ? "出差" : "外出");
        } else if (leaveDays.compareTo(ZERO) > 0) {
            day.setRemark("半天" + (StringUtils.hasText(leaveRemark) ? leaveRemark : "请假"));
        }
        return persist(day, save);
    }

    @Transactional
    public int recalculateMonth(Long userId, String period) {
        YearMonth month;
        try {
            month = YearMonth.parse(period);
        } catch (Exception ex) {
            throw BizException.badRequest("月份格式应为 YYYY-MM");
        }
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        LocalDate today = LocalDate.now();
        if (end.isAfter(today)) {
            end = today;
        }
        if (start.isAfter(end)) {
            return 0;
        }
        return recalculateRange(userId, start, end);
    }

    @Transactional
    public int recalculateRange(Long userId, LocalDate start, LocalDate end) {
        int changed = 0;
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            calculate(userId, date, true);
            changed++;
        }
        return changed;
    }

    public int settleAll(LocalDate date) {
        List<SysUser> users = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getStatus, 1));
        int count = 0;
        for (SysUser user : users) {
            try {
                calculate(user.getId(), date, true);
                count++;
            } catch (Exception ex) {
                // One employee's bad data must not stop the nightly settlement.
                log.warn("attendance settle failed for user {} on {}: {}", user.getId(), date, ex.getMessage());
            }
        }
        return count;
    }

    public List<HrAttendanceDay> days(Long userId, LocalDate start, LocalDate end) {
        return dayMapper.selectList(Wrappers.<HrAttendanceDay>lambdaQuery()
                .eq(HrAttendanceDay::getUserId, userId)
                .between(HrAttendanceDay::getWorkDate, start, end)
                .orderByAsc(HrAttendanceDay::getWorkDate));
    }

    private HrAttendanceDay baseDay(Long userId, LocalDate date, HrAttendanceGroup group, ShiftRule rule,
                                    String dayType) {
        HrAttendanceDay day = new HrAttendanceDay();
        day.setUserId(userId);
        day.setWorkDate(date);
        day.setGroupId(group.getId());
        day.setShiftId(rule.shiftId());
        day.setDayType(dayType);
        day.setStatus(HrAttendanceDay.STATUS_NORMAL);
        day.setLateMinutes(0);
        day.setLateCount(0);
        day.setEarlyMinutes(0);
        day.setAbsentMinutes(0);
        day.setWorkMinutes(0);
        day.setOvertimeMinutes(0);
        day.setMissingCount(0);
        day.setLeaveDays(ZERO);
        return day;
    }

    private HrAttendanceDay persist(HrAttendanceDay day, boolean save) {
        if (!save) {
            return day;
        }
        HrAttendanceDay existing = dayMapper.selectOne(Wrappers.<HrAttendanceDay>lambdaQuery()
                .eq(HrAttendanceDay::getUserId, day.getUserId())
                .eq(HrAttendanceDay::getWorkDate, day.getWorkDate())
                .last("limit 1"));
        if (day.getManualOverride() == null) {
            day.setManualOverride(0);
        }
        if (existing == null) {
            dayMapper.insert(day);
            return day;
        }
        existing.setGroupId(day.getGroupId());
        existing.setShiftId(day.getShiftId());
        existing.setDayType(day.getDayType());
        existing.setStatus(day.getStatus());
        existing.setInTime(day.getInTime());
        existing.setOutTime(day.getOutTime());
        existing.setLateMinutes(day.getLateMinutes());
        existing.setLateCount(day.getLateCount());
        existing.setEarlyMinutes(day.getEarlyMinutes());
        existing.setAbsentMinutes(day.getAbsentMinutes());
        existing.setWorkMinutes(day.getWorkMinutes());
        existing.setOvertimeMinutes(day.getOvertimeMinutes());
        existing.setMissingCount(day.getMissingCount());
        existing.setLeaveDays(day.getLeaveDays());
        existing.setRemark(day.getRemark());
        existing.setManualOverride(day.getManualOverride());
        dayMapper.updateById(existing);
        return existing;
    }

    /** Admin manual adjustment on a daily settlement row (hr:attendance:update). */
    @Transactional
    public HrAttendanceDay adjustDay(com.huagong.erp.platform.performance.attendance.dto.AttendanceDayAdjustRequest req) {
        Long userId = req.userId();
        LocalDate date = req.workDate();
        String action = req.action();
        String reason = req.reason().trim();
        HrAttendanceGroup group = groupService.getUserGroup(userId);
        ShiftRule rule = shiftService.rule(group.getShiftId());
        int slot = req.slotNo() == null || req.slotNo() < 1 ? 1 : req.slotNo();
        if (rule.segmentCount() > 0 && slot > rule.segmentCount()) {
            throw BizException.badRequest("打卡时段不存在");
        }

        if ("RESET".equals(action)) {
            clearManualFlag(userId, date);
            HrAttendanceDay fresh = calculateInternal(userId, date, true, true);
            fresh.setRemark("管理员恢复自动结算（" + reason + "）");
            dayMapper.updateById(fresh);
            return fresh;
        }

        if ("CLOCK".equals(action)) {
            LocalTime inTime = StringUtils.hasText(req.inTime()) ? parseTime(req.inTime()) : null;
            LocalTime outTime = StringUtils.hasText(req.outTime()) ? parseTime(req.outTime()) : null;
            if (inTime == null && outTime == null) {
                throw BizException.badRequest("请至少填写上班或下班时间");
            }
            clearManualFlag(userId, date);
            if (inTime != null) {
                upsertAdminClock(userId, date, slot, HrAttendanceClock.IN, inTime, group, rule, reason);
            }
            if (outTime != null) {
                upsertAdminClock(userId, date, slot, HrAttendanceClock.OUT, outTime, group, rule, reason);
            }
            HrAttendanceDay fresh = calculateInternal(userId, date, true, true);
            fresh.setRemark("管理员修正打卡（" + reason + "）");
            dayMapper.updateById(fresh);
            return fresh;
        }

        HrAttendanceDay day = calculateInternal(userId, date, false, true);
        if ("ABSENT".equals(action)) {
            boolean workday = HrAttendanceDay.TYPE_WORKDAY.equals(day.getDayType());
            if (!workday) {
                throw BizException.badRequest("非工作日无需标记旷工");
            }
            day.setDayType(HrAttendanceDay.TYPE_WORKDAY);
            day.setStatus(HrAttendanceDay.STATUS_ABSENT);
            day.setInTime(null);
            day.setOutTime(null);
            day.setLateMinutes(0);
            day.setLateCount(0);
            day.setEarlyMinutes(0);
            day.setMissingCount(Math.max(1, rule.segmentCount() * 2));
            day.setAbsentMinutes(standardMinutes(rule));
            day.setWorkMinutes(0);
            day.setLeaveDays(ZERO);
            day.setManualOverride(1);
            day.setRemark("管理员标记旷工（" + reason + "）");
            return persist(day, true);
        }

        // NORMAL: 视为当天正常出勤，清除迟到/早退/缺卡/旷工，保留打卡时间或按班次补齐以便月结计实出勤。
        day.setDayType(HrAttendanceDay.TYPE_WORKDAY);
        day.setStatus(HrAttendanceDay.STATUS_NORMAL);
        LocalTime start = rule.segmentCount() > 0 ? rule.start(0) : LocalTime.of(9, 0);
        LocalTime end = rule.segmentCount() > 0 ? rule.lastEnd() : LocalTime.of(18, 0);
        LocalDateTime in = day.getInTime() != null ? day.getInTime() : LocalDateTime.of(date, start);
        LocalDateTime out = day.getOutTime() != null ? day.getOutTime() : LocalDateTime.of(date, end);
        if (!out.isAfter(in)) {
            out = LocalDateTime.of(date, end);
        }
        day.setInTime(in);
        day.setOutTime(out);
        day.setWorkMinutes((int) Duration.between(in, out).toMinutes());
        day.setLateMinutes(0);
        day.setLateCount(0);
        day.setEarlyMinutes(0);
        day.setMissingCount(0);
        day.setAbsentMinutes(0);
        day.setLeaveDays(ZERO);
        day.setManualOverride(1);
        day.setRemark("管理员调整：正常出勤（" + reason + "）");
        return persist(day, true);
    }

    private void clearManualFlag(Long userId, LocalDate date) {
        dayMapper.update(null, Wrappers.<HrAttendanceDay>lambdaUpdate()
                .eq(HrAttendanceDay::getUserId, userId)
                .eq(HrAttendanceDay::getWorkDate, date)
                .set(HrAttendanceDay::getManualOverride, 0));
    }

    private void upsertAdminClock(Long userId, LocalDate date, int slot, String type, LocalTime time,
                                  HrAttendanceGroup group, ShiftRule rule, String reason) {
        HrAttendanceClock existing = clockMapper.selectOne(Wrappers.<HrAttendanceClock>lambdaQuery()
                .eq(HrAttendanceClock::getUserId, userId)
                .eq(HrAttendanceClock::getWorkDate, date)
                .eq(HrAttendanceClock::getClockType, type)
                .eq(HrAttendanceClock::getSlotNo, slot)
                .last("limit 1"));
        LocalDateTime clockTime = LocalDateTime.of(date, time);
        if (HrAttendanceClock.OUT.equals(type) && time.isBefore(rule.segmentCount() > 0 ? rule.start(0) : LocalTime.of(9, 0))) {
            clockTime = clockTime.plusDays(1);
        }
        HrAttendanceClock clock = existing == null ? new HrAttendanceClock() : existing;
        clock.setUserId(userId);
        clock.setWorkDate(date);
        clock.setClockType(type);
        clock.setSlotNo(slot);
        clock.setClockTime(clockTime);
        clock.setMethod(HrAttendanceClock.METHOD_MAKEUP);
        clock.setSource(HrAttendanceClock.SOURCE_MAKEUP);
        clock.setGroupId(group.getId());
        clock.setShiftId(rule.shiftId());
        clock.setReason("管理员修正打卡：" + reason);
        clock.setStatus(HrAttendanceClock.STATUS_NORMAL);
        if (existing == null) {
            clockMapper.insert(clock);
        } else {
            clockMapper.updateById(clock);
        }
    }

    private static LocalTime parseTime(String raw) {
        try {
            String v = raw.trim();
            return LocalTime.parse(v.length() == 5 ? v + ":00" : v);
        } catch (RuntimeException ex) {
            throw BizException.badRequest("时间格式应为 HH:mm");
        }
    }

    private static HrAttendanceClock find(List<HrAttendanceClock> clocks, int slot, String type) {
        for (HrAttendanceClock clock : clocks) {
            if (HrAttendanceClock.IN.equals(type) && HrAttendanceClock.IN.equals(clock.getClockType())
                    && slotOf(clock) == slot) {
                return clock;
            }
            if (HrAttendanceClock.OUT.equals(type) && HrAttendanceClock.OUT.equals(clock.getClockType())
                    && slotOf(clock) == slot) {
                return clock;
            }
        }
        return null;
    }

    private static int slotOf(HrAttendanceClock clock) {
        return clock.getSlotNo() == null || clock.getSlotNo() < 1 ? 1 : clock.getSlotNo();
    }

    private static int minutes(LocalTime from, LocalTime to) {
        return (int) Math.max(0, Duration.between(from, to).toMinutes());
    }

    /** Standard full-day shift minutes for the user (denominator when converting absent minutes to days). */
    public int standardDailyMinutes(Long userId) {
        HrAttendanceGroup group = groupService.getUserGroup(userId);
        return standardMinutes(shiftService.rule(group.getShiftId()));
    }

    /** Full-month workdays for the user's shift/holiday calendar (hire-date aware), used as payroll divisor. */
    public int fullMonthWorkdays(Long userId, YearMonth month) {
        HrAttendanceGroup group = groupService.getUserGroup(userId);
        ShiftRule rule = shiftService.rule(group.getShiftId());
        HrEmployee employee = employeeMapper.selectOne(Wrappers.<HrEmployee>lambdaQuery()
                .eq(HrEmployee::getUserId, userId)
                .last("limit 1"));
        LocalDate hireDate = employee != null ? employee.getHireDate() : null;
        java.util.Map<LocalDate, String> holidayTypes = new java.util.HashMap<>();
        for (HrHoliday h : holidayMapper.selectList(Wrappers.<HrHoliday>lambdaQuery()
                .between(HrHoliday::getHolidayDate, month.atDay(1), month.atEndOfMonth()))) {
            holidayTypes.put(h.getHolidayDate(), h.getType());
        }
        int count = 0;
        for (LocalDate d = month.atDay(1); !d.isAfter(month.atEndOfMonth()); d = d.plusDays(1)) {
            if (hireDate != null && d.isBefore(hireDate)) {
                continue;
            }
            String type = holidayTypes.get(d);
            boolean work = type != null ? HrHoliday.WORKDAY.equals(type) : rule.isWorkday(d.getDayOfWeek());
            if (work) {
                count++;
            }
        }
        return count;
    }

    /** Boundary time separating AM and PM half-day leave, chosen near half of total work minutes. */
    private static LocalTime halfDayBoundary(ShiftRule rule) {
        if (rule.segmentCount() <= 1) {
            if (rule.segmentCount() == 0) {
                return LocalTime.NOON;
            }
            int span = (int) Duration.between(rule.start(0), rule.end(0)).toMinutes();
            return rule.start(0).plusMinutes(span / 2);
        }
        int totalWork = standardMinutes(rule);
        int cum = 0;
        LocalTime best = rule.end(0);
        double bestDiff = Double.MAX_VALUE;
        for (int i = 0; i < rule.segmentCount() - 1; i++) {
            cum += (int) Duration.between(rule.start(i), rule.end(i)).toMinutes();
            double diff = Math.abs(cum - totalWork / 2.0);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = rule.end(i);
            }
        }
        return best;
    }

    private static int standardMinutes(ShiftRule rule) {
        int total = 0;
        for (int i = 0; i < rule.segmentCount(); i++) {
            total += (int) Duration.between(rule.start(i), rule.end(i)).toMinutes();
        }
        return total;
    }
}
