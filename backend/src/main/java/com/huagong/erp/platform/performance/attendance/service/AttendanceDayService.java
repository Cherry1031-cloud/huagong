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
        if (workday) {
            List<HrLeaveRequest> leaves = leaveRequestMapper.selectList(
                    Wrappers.<HrLeaveRequest>lambdaQuery()
                            .eq(HrLeaveRequest::getUserId, userId)
                            .eq(HrLeaveRequest::getStatus, HrLeaveRequest.APPROVED)
                            .le(HrLeaveRequest::getStartDate, date)
                            .ge(HrLeaveRequest::getEndDate, date));
            for (HrLeaveRequest leave : leaves) {
                leaveDays = leaveDays.add(StringUtils.hasText(leave.getHalfDay())
                        ? new BigDecimal("0.5") : BigDecimal.ONE);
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

        int lateMinutes = 0;
        int lateCount = 0;
        int earlyMinutes = 0;
        int missing = 0;
        int workMinutes = 0;
        LocalDateTime inTime = null;
        LocalDateTime outTime = null;

        for (int i = 0; i < rule.segmentCount(); i++) {
            int slot = i + 1;
            LocalTime segStart = rule.start(i);
            LocalTime segEnd = rule.end(i);
            HrAttendanceClock in = find(clocks, slot, HrAttendanceClock.IN);
            HrAttendanceClock out = find(clocks, slot, HrAttendanceClock.OUT);

            if (in != null) {
                if (inTime == null || in.getClockTime().isBefore(inTime)) {
                    inTime = in.getClockTime();
                }
                if (!rule.free()) {
                    LocalTime latest = segStart.plusMinutes(flexStart + graceLate);
                    if (in.getClockTime().toLocalTime().isAfter(latest)) {
                        lateCount++;
                        lateMinutes += minutes(latest, in.getClockTime().toLocalTime());
                    }
                }
            } else if (!isToday || nowTime.isAfter(segStart.plusMinutes(flexStart + graceLate))) {
                missing++;
            }

            if (out != null) {
                if (outTime == null || out.getClockTime().isAfter(outTime)) {
                    outTime = out.getClockTime();
                }
                if (!rule.free()) {
                    LocalTime earliest = segEnd.minusMinutes(flexEnd + graceEarly);
                    if (out.getClockTime().toLocalTime().isBefore(earliest)) {
                        earlyMinutes += minutes(out.getClockTime().toLocalTime(), earliest);
                    }
                }
            } else if (!isToday || nowTime.isAfter(segEnd)) {
                missing++;
            }

            if (in != null && out != null && out.getClockTime().isAfter(in.getClockTime())) {
                workMinutes += (int) Duration.between(in.getClockTime(), out.getClockTime()).toMinutes();
            }
        }

        // 已批准外出/出差/请假只豁免缺卡，不抹掉当天已发生的迟到/早退。
        if (excused || leaveDays.compareTo(ZERO) > 0) {
            missing = 0;
        }

        boolean hasClock = inTime != null || outTime != null;
        String status;
        if (missing > 0 && !hasClock) {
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
            if (outTime.toLocalTime().isAfter(lastEnd.plusMinutes(threshold))) {
                overtime = minutes(lastEnd, outTime.toLocalTime());
            }
        } else if (!workday && workMinutes > 0) {
            overtime = workMinutes;
        }
        overtime = Math.max(overtime, applyOvertime);

        int standardMinutes = standardMinutes(rule);
        int absentMinutes = 0;
        if (HrAttendanceDay.STATUS_ABSENT.equals(status)) {
            absentMinutes = standardMinutes;
        } else if (missing > 0) {
            absentMinutes = (int) Math.round(standardMinutes * (missing / (2.0 * Math.max(1, rule.segmentCount()))));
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
        dayMapper.updateById(existing);
        return existing;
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

    private static int standardMinutes(ShiftRule rule) {
        int total = 0;
        for (int i = 0; i < rule.segmentCount(); i++) {
            total += (int) Duration.between(rule.start(i), rule.end(i)).toMinutes();
        }
        return total;
    }
}
