package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceApplyQuery;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceApplyRequest;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceApplyView;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceApply;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceApplyMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceClockMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class AttendanceApplyService {

    public static final String BIZ_TYPE = "ATTENDANCE_APPLY";

    private final HrAttendanceApplyMapper applyMapper;
    private final HrAttendanceClockMapper clockMapper;
    private final ApprovalService approvalService;
    private final SysUserMapper userMapper;
    private final AttendanceGroupService groupService;
    private final ShiftService shiftService;
    private final AttendanceDayService dayService;
    private final com.huagong.erp.platform.performance.attendance.mapper.HrHolidayMapper holidayMapper;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    @Transactional
    public AttendanceApplyView submit(Long userId, AttendanceApplyRequest request) {
        String type = request.applyType();
        LocalDateTime startTime = request.startTime();
        LocalDateTime endTime = request.endTime();
        Integer slotNo = request.slotNo();
        String clockType = request.clockType();
        BigDecimal duration = request.duration();

        if (HrAttendanceApply.TYPE_MAKEUP.equals(type)) {
            slotNo = slotNo == null ? 1 : slotNo;
            clockType = StringUtils.hasText(clockType) ? clockType : HrAttendanceClock.IN;
            if (!HrAttendanceClock.IN.equals(clockType) && !HrAttendanceClock.OUT.equals(clockType)) {
                throw BizException.badRequest("补卡类型不合法");
            }
            HrAttendanceGroup group = groupService.getUserGroup(userId);
            ShiftRule rule = shiftService.rule(group.getShiftId());
            if (slotNo < 1 || slotNo > Math.max(1, rule.segmentCount())) {
                throw BizException.badRequest("补卡时段不存在");
            }
            var holiday = holidayMapper.selectOne(Wrappers.<com.huagong.erp.platform.performance.attendance.entity.HrHoliday>lambdaQuery()
                    .eq(com.huagong.erp.platform.performance.attendance.entity.HrHoliday::getHolidayDate, request.applyDate())
                    .last("limit 1"));
            boolean workday = holiday != null
                    ? com.huagong.erp.platform.performance.attendance.entity.HrHoliday.WORKDAY.equals(holiday.getType())
                    : rule.isWorkday(request.applyDate().getDayOfWeek());
            if (!workday) {
                throw BizException.badRequest("补卡日期不是工作日，无需补卡");
            }
            Long pendingMakeup = applyMapper.selectCount(Wrappers.<HrAttendanceApply>lambdaQuery()
                    .eq(HrAttendanceApply::getUserId, userId)
                    .eq(HrAttendanceApply::getApplyType, HrAttendanceApply.TYPE_MAKEUP)
                    .eq(HrAttendanceApply::getStatus, HrAttendanceApply.PENDING)
                    .eq(HrAttendanceApply::getApplyDate, request.applyDate())
                    .eq(HrAttendanceApply::getSlotNo, slotNo)
                    .eq(HrAttendanceApply::getClockType, clockType));
            if (pendingMakeup != null && pendingMakeup > 0) {
                throw BizException.conflict("该时段已有待审批的补卡申请，请勿重复提交");
            }
            // 跨天凌晨下班卡（如下班时间 01:00）自动归属到次日
            if (HrAttendanceClock.OUT.equals(clockType) && startTime != null
                    && startTime.toLocalDate().equals(request.applyDate())
                    && startTime.toLocalTime().isBefore(rule.start(0))) {
                startTime = startTime.plusDays(1);
            }
        } else if (HrAttendanceApply.TYPE_OVERTIME.equals(type)) {
            if (startTime == null || endTime == null) {
                throw BizException.badRequest("加班申请需要填写开始和结束时间");
            }
            // 同日填写的 18:00~02:00 视为次日 02:00 下班
            if (endTime.isBefore(startTime) && endTime.toLocalDate().equals(startTime.toLocalDate())) {
                endTime = endTime.plusDays(1);
            }
            if (!endTime.isAfter(startTime)) {
                throw BizException.badRequest("加班结束时间必须晚于开始时间");
            }
            if (duration == null || duration.compareTo(BigDecimal.ZERO) <= 0) {
                duration = BigDecimal.valueOf(Duration.between(startTime, endTime).toMinutes())
                        .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
            }
            if (duration.compareTo(BigDecimal.ZERO) <= 0) {
                throw BizException.badRequest("加班时长必须大于 0");
            }
        }

        HrAttendanceApply apply = new HrAttendanceApply();
        apply.setCode(nextCode());
        apply.setUserId(userId);
        apply.setApplyType(type);
        apply.setApplyDate(request.applyDate());
        apply.setStartTime(startTime);
        apply.setEndTime(endTime);
        apply.setSlotNo(slotNo);
        apply.setClockType(clockType);
        apply.setDuration(duration);
        apply.setReason(request.reason().trim());
        apply.setStatus(HrAttendanceApply.PENDING);
        applyMapper.insert(apply);

        Long approvalId = approvalService.start(BIZ_TYPE, apply.getId(), apply.getCode(),
                titleOf(apply), BigDecimal.ZERO, approvalPayloadOf(apply));
        if (approvalId == null) {
            apply.setStatus(HrAttendanceApply.APPROVED);
            applyMapper.updateById(apply);
            applyEffect(apply);
        } else {
            apply.setApprovalInstanceId(approvalId);
            applyMapper.updateById(apply);
        }
        return toView(apply, userMapper.selectById(userId));
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!BIZ_TYPE.equals(event.bizType())) {
            return;
        }
        HrAttendanceApply apply = applyMapper.selectById(event.bizId());
        if (apply == null || !HrAttendanceApply.PENDING.equals(apply.getStatus())) {
            return;
        }
        apply.setStatus(event.approved() ? HrAttendanceApply.APPROVED : HrAttendanceApply.REJECTED);
        applyMapper.updateById(apply);
        if (event.approved()) {
            applyEffect(apply);
        }
    }

    @Transactional
    public void cancel(Long userId, Long id) {
        HrAttendanceApply apply = applyMapper.selectById(id);
        if (apply == null || !userId.equals(apply.getUserId())) {
            throw BizException.notFound("申请不存在");
        }
        if (!HrAttendanceApply.PENDING.equals(apply.getStatus())) {
            throw BizException.conflict("当前状态不可撤销");
        }
        apply.setStatus(HrAttendanceApply.CANCELLED);
        applyMapper.updateById(apply);
        approvalService.cancel(BIZ_TYPE, id);
    }

    public PageResult<AttendanceApplyView> myPage(Long userId, AttendanceApplyQuery query) {
        var wrapper = Wrappers.<HrAttendanceApply>lambdaQuery()
                .eq(HrAttendanceApply::getUserId, userId);
        applyFilters(wrapper, query);
        wrapper.orderByDesc(HrAttendanceApply::getCreatedAt).orderByDesc(HrAttendanceApply::getId);
        Page<HrAttendanceApply> page = applyMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PageResult<AttendanceApplyView> adminPage(AttendanceApplyQuery query) {
        var wrapper = Wrappers.<HrAttendanceApply>lambdaQuery();
        applyFilters(wrapper, query);
        wrapper.orderByDesc(HrAttendanceApply::getCreatedAt).orderByDesc(HrAttendanceApply::getId);
        Page<HrAttendanceApply> page = applyMapper.selectPage(query.toPage(), wrapper);
        List<AttendanceApplyView> views = page.getRecords().stream()
                .map(apply -> toView(apply, userMapper.selectById(apply.getUserId())))
                .map(view -> new AttendanceApplyView(view.id(), view.code(), view.userId(), view.username(),
                        view.realName(), view.applyType(), view.applyDate(), view.startTime(), view.endTime(),
                        view.slotNo(), view.clockType(), view.duration(), view.reason(), view.status(),
                        view.approvalInstanceId(), view.remark(), view.createdAt(),
                        approvalService.canActOn(view.approvalInstanceId())))
                .toList();
        return new PageResult<>(views, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /** Admin attendance-page approval action: delegates to ApprovalService so task/role permissions still apply. */
    @Transactional
    public void decideApply(Long id, boolean approved, String comment) {
        HrAttendanceApply apply = applyMapper.selectById(id);
        if (apply == null) {
            throw BizException.notFound("申请不存在");
        }
        if (!HrAttendanceApply.PENDING.equals(apply.getStatus()) || apply.getApprovalInstanceId() == null) {
            throw BizException.conflict("该申请不在待审批状态或无需审批");
        }
        if (approved) {
            approvalService.approve(apply.getApprovalInstanceId(), comment);
        } else {
            approvalService.reject(apply.getApprovalInstanceId(), comment);
        }
    }

    /** Applies the approved application to attendance data and re-evaluates the day. */
    private void applyEffect(HrAttendanceApply apply) {
        if (HrAttendanceApply.TYPE_MAKEUP.equals(apply.getApplyType())) {
            HrAttendanceGroup group = groupService.getUserGroup(apply.getUserId());
            ShiftRule rule = shiftService.rule(group.getShiftId());
            int slot = apply.getSlotNo() == null || apply.getSlotNo() < 1 ? 1 : apply.getSlotNo();
            String type = StringUtils.hasText(apply.getClockType())
                    ? apply.getClockType() : HrAttendanceClock.IN;
            HrAttendanceClock exists = clockMapper.selectOne(Wrappers.<HrAttendanceClock>lambdaQuery()
                    .eq(HrAttendanceClock::getUserId, apply.getUserId())
                    .eq(HrAttendanceClock::getWorkDate, apply.getApplyDate())
                    .eq(HrAttendanceClock::getClockType, type)
                    .eq(HrAttendanceClock::getSlotNo, slot)
                    .last("limit 1"));
            if (exists != null) {
                // 员工已打过该时段卡时按批准的补卡时间修正原记录，避免“批准了但没生效”。
                if (apply.getStartTime() != null) {
                    exists.setClockTime(apply.getStartTime());
                }
                exists.setMethod(HrAttendanceClock.METHOD_MAKEUP);
                exists.setSource(HrAttendanceClock.SOURCE_MAKEUP);
                exists.setReason(truncate("补卡修正：" + apply.getReason(), 500));
                clockMapper.updateById(exists);
            } else {
                LocalDateTime clockTime = apply.getStartTime();
                if (clockTime == null) {
                    int idx = Math.min(Math.max(slot - 1, 0), Math.max(0, rule.segmentCount() - 1));
                    LocalTime time = HrAttendanceClock.IN.equals(type)
                            ? (rule.segmentCount() > 0 ? rule.start(idx) : LocalTime.of(9, 0))
                            : (rule.segmentCount() > 0 ? rule.end(idx) : LocalTime.of(18, 0));
                    clockTime = LocalDateTime.of(apply.getApplyDate(), time);
                }
                HrAttendanceClock clock = new HrAttendanceClock();
                clock.setUserId(apply.getUserId());
                clock.setWorkDate(apply.getApplyDate());
                clock.setClockType(type);
                clock.setSlotNo(slot);
                clock.setSlotLabel(rule.segmentCount() > 1
                        ? "第" + slot + "段" + (HrAttendanceClock.IN.equals(type) ? "上班" : "下班")
                        : (HrAttendanceClock.IN.equals(type) ? "上班" : "下班"));
                clock.setClockTime(clockTime);
                clock.setMethod(HrAttendanceClock.METHOD_MAKEUP);
                clock.setSource(HrAttendanceClock.SOURCE_MAKEUP);
                clock.setGroupId(group.getId());
                clock.setShiftId(rule.shiftId());
                clock.setReason(truncate("补卡：" + apply.getReason(), 500));
                clock.setStatus(HrAttendanceClock.STATUS_NORMAL);
                clockMapper.insert(clock);
            }
        }
        dayService.calculate(apply.getUserId(), apply.getApplyDate(), true);
    }

    private void applyFilters(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<HrAttendanceApply> wrapper,
                              AttendanceApplyQuery query) {
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(HrAttendanceApply::getStatus, query.getStatus());
        }
        if (StringUtils.hasText(query.getApplyType())) {
            wrapper.eq(HrAttendanceApply::getApplyType, query.getApplyType());
        }
        if (query.getUserId() != null) {
            wrapper.eq(HrAttendanceApply::getUserId, query.getUserId());
        }
        if (StringUtils.hasText(query.getMonth())) {
            YearMonth month;
            try {
                month = YearMonth.parse(query.getMonth());
            } catch (Exception ex) {
                throw BizException.badRequest("月份格式应为 YYYY-MM");
            }
            wrapper.between(HrAttendanceApply::getApplyDate, month.atDay(1), month.atEndOfMonth());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(HrAttendanceApply::getCode, keyword)
                    .or().like(HrAttendanceApply::getReason, keyword));
        }
    }

    private List<AttendanceApplyView> toViews(List<HrAttendanceApply> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Map<Long, SysUser> users = new HashMap<>();
        for (HrAttendanceApply item : records) {
            if (item.getUserId() != null) {
                users.computeIfAbsent(item.getUserId(), userMapper::selectById);
            }
        }
        return records.stream().map(item -> toView(item, users.get(item.getUserId()))).toList();
    }

    private AttendanceApplyView toView(HrAttendanceApply apply, SysUser user) {
        return new AttendanceApplyView(apply.getId(), apply.getCode(), apply.getUserId(),
                user == null ? null : user.getUsername(), user == null ? null : user.getRealName(),
                apply.getApplyType(), apply.getApplyDate(), apply.getStartTime(), apply.getEndTime(),
                apply.getSlotNo(), apply.getClockType(), apply.getDuration(), apply.getReason(),
                apply.getStatus(), apply.getApprovalInstanceId(), apply.getRemark(), apply.getCreatedAt(), false);
    }

    private static String titleOf(HrAttendanceApply apply) {
        String label = switch (apply.getApplyType()) {
            case HrAttendanceApply.TYPE_MAKEUP -> "补卡申请";
            case HrAttendanceApply.TYPE_OVERTIME -> "加班申请";
            case HrAttendanceApply.TYPE_OUTING -> "外出申请";
            case HrAttendanceApply.TYPE_TRIP -> "出差申请";
            default -> "考勤申请";
        };
        StringBuilder title = new StringBuilder(label).append("：").append(apply.getApplyDate());
        if (HrAttendanceApply.TYPE_MAKEUP.equals(apply.getApplyType()) && StringUtils.hasText(apply.getClockType())) {
            title.append(" ").append(HrAttendanceClock.IN.equals(apply.getClockType()) ? "上班卡" : "下班卡");
        }
        return title.toString();
    }

    /** Human-readable JSON payload so approvers in App/Web can review makeup time, slot and reason. */
    private String approvalPayloadOf(HrAttendanceApply apply) {
        try {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            String label = switch (apply.getApplyType()) {
                case HrAttendanceApply.TYPE_MAKEUP -> "补卡";
                case HrAttendanceApply.TYPE_OVERTIME -> "加班";
                case HrAttendanceApply.TYPE_OUTING -> "外出";
                case HrAttendanceApply.TYPE_TRIP -> "出差";
                default -> apply.getApplyType();
            };
            map.put("申请类型", label);
            map.put("申请日期", apply.getApplyDate().toString());
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            if (apply.getSlotNo() != null) {
                map.put("打卡时段", "第" + apply.getSlotNo() + "段");
            }
            if (StringUtils.hasText(apply.getClockType())) {
                map.put("补卡类型", HrAttendanceClock.IN.equals(apply.getClockType()) ? "上班卡" : "下班卡");
            }
            if (apply.getStartTime() != null) {
                map.put(HrAttendanceApply.TYPE_MAKEUP.equals(apply.getApplyType()) ? "补卡时间" : "开始时间",
                        apply.getStartTime().format(fmt));
            }
            if (apply.getEndTime() != null) {
                map.put("结束时间", apply.getEndTime().format(fmt));
            }
            if (apply.getDuration() != null) {
                map.put("时长（小时）", apply.getDuration().stripTrailingZeros().toPlainString());
            }
            map.put("申请理由", apply.getReason());
            return objectMapper.writeValueAsString(map);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String nextCode() {
        return "AT" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
