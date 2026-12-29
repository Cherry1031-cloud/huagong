package com.huagong.erp.platform.performance.leave.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceDayService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceSettingService;
import com.huagong.erp.platform.performance.leave.dto.LeaveQuery;
import com.huagong.erp.platform.performance.leave.dto.LeaveRequestPayload;
import com.huagong.erp.platform.performance.leave.dto.LeaveRequestView;
import com.huagong.erp.platform.performance.leave.dto.LeaveTypeView;
import com.huagong.erp.platform.performance.leave.entity.HrLeaveRequest;
import com.huagong.erp.platform.performance.leave.entity.HrLeaveType;
import com.huagong.erp.platform.performance.leave.mapper.HrLeaveRequestMapper;
import com.huagong.erp.platform.performance.leave.mapper.HrLeaveTypeMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class LeaveService {

    public static final String BIZ_TYPE = "LEAVE_REQUEST";

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final HrLeaveTypeMapper typeMapper;
    private final HrLeaveRequestMapper requestMapper;
    private final AttendanceSettingService settingService;
    private final AttendanceDayService attendanceDayService;
    private final ApprovalService approvalService;
    private final SysUserMapper userMapper;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    public List<LeaveTypeView> types(Long userId) {
        ensureDefaultTypes();
        int year = LocalDate.now().getYear();
        return typeMapper.selectList(Wrappers.<HrLeaveType>lambdaQuery()
                        .eq(HrLeaveType::getStatus, 1)
                        .orderByAsc(HrLeaveType::getSort))
                .stream().map(type -> {
                    BigDecimal quota = type.getAnnualQuotaDays();
                    BigDecimal used = usedDays(userId, type.getId(), year);
                    BigDecimal remaining = quota == null ? null
                            : quota.subtract(used).max(ZERO);
                    return new LeaveTypeView(type.getId(), type.getCode(), type.getName(),
                            quota, used, remaining);
                }).toList();
    }

    public PageResult<LeaveRequestView> myRequests(Long userId, PageParam query) {
        SysUser user = userMapper.selectById(userId);
        Page<HrLeaveRequest> page = requestMapper.selectPage(query.toPage(),
                Wrappers.<HrLeaveRequest>lambdaQuery()
                        .eq(HrLeaveRequest::getUserId, userId)
                        .orderByDesc(HrLeaveRequest::getCreatedAt)
                        .orderByDesc(HrLeaveRequest::getId));
        return new PageResult<>(page.getRecords().stream()
                .map(item -> toView(item, user)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PageResult<LeaveRequestView> adminPage(LeaveQuery query) {
        var wrapper = Wrappers.<HrLeaveRequest>lambdaQuery();
        if (query.getUserId() != null) {
            wrapper.eq(HrLeaveRequest::getUserId, query.getUserId());
        }
        if (org.springframework.util.StringUtils.hasText(query.getStatus())) {
            wrapper.eq(HrLeaveRequest::getStatus, query.getStatus());
        }
        if (org.springframework.util.StringUtils.hasText(query.getMonth())) {
            java.time.YearMonth month;
            try {
                month = java.time.YearMonth.parse(query.getMonth());
            } catch (Exception ex) {
                throw BizException.badRequest("月份格式应为 YYYY-MM");
            }
            wrapper.le(HrLeaveRequest::getStartDate, month.atEndOfMonth())
                    .ge(HrLeaveRequest::getEndDate, month.atDay(1));
        }
        if (org.springframework.util.StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(HrLeaveRequest::getTypeName, keyword)
                    .or().like(HrLeaveRequest::getReason, keyword)
                    .or().like(HrLeaveRequest::getCode, keyword));
        }
        wrapper.orderByDesc(HrLeaveRequest::getCreatedAt).orderByDesc(HrLeaveRequest::getId);
        Page<HrLeaveRequest> page = requestMapper.selectPage(query.toPage(), wrapper);
        java.util.Map<Long, SysUser> users = new java.util.HashMap<>();
        return new PageResult<>(page.getRecords().stream().map(item -> {
            SysUser user = item.getUserId() == null ? null
                    : users.computeIfAbsent(item.getUserId(), userMapper::selectById);
            return toView(item, user);
        }).toList(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public LeaveRequestView submit(Long userId, LeaveRequestPayload payload) {
        if (payload.startDate().isAfter(payload.endDate())) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }
        HrLeaveType type = typeMapper.selectById(payload.typeId());
        if (type == null || !Integer.valueOf(1).equals(type.getStatus())) {
            throw BizException.badRequest("请假类型不可用");
        }
        BigDecimal days;
        if (org.springframework.util.StringUtils.hasText(payload.halfDay())) {
            if (!payload.startDate().equals(payload.endDate())) {
                throw BizException.badRequest("半天假只能选择同一天");
            }
            if (!settingService.isWorkday(payload.startDate())) {
                throw BizException.badRequest("所选日期不是工作日");
            }
            days = new BigDecimal("0.5");
        } else {
            days = workdays(payload.startDate(), payload.endDate());
        }
        if (days.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("请假区间内没有工作日");
        }

        Long overlap = requestMapper.selectCount(Wrappers.<HrLeaveRequest>lambdaQuery()
                .eq(HrLeaveRequest::getUserId, userId)
                .in(HrLeaveRequest::getStatus, HrLeaveRequest.PENDING, HrLeaveRequest.APPROVED)
                .le(HrLeaveRequest::getStartDate, payload.endDate())
                .ge(HrLeaveRequest::getEndDate, payload.startDate())
                // 同一天的上午半天和下午半天不重叠，可同时分开申请
                .and(org.springframework.util.StringUtils.hasText(payload.halfDay()),
                        w -> w.isNull(HrLeaveRequest::getHalfDay)
                                .or().eq(HrLeaveRequest::getHalfDay, payload.halfDay())));
        if (overlap != null && overlap > 0) {
            throw BizException.conflict("请假区间与已有申请重叠");
        }

        if (type.getAnnualQuotaDays() != null) {
            BigDecimal used = usedDays(userId, type.getId(), payload.startDate().getYear());
            if (used.add(days).compareTo(type.getAnnualQuotaDays()) > 0) {
                throw BizException.badRequest("剩余" + type.getName() + "不足");
            }
        }

        HrLeaveRequest request = new HrLeaveRequest();
        request.setCode(nextCode());
        request.setUserId(userId);
        request.setTypeId(type.getId());
        request.setTypeName(type.getName());
        request.setStartDate(payload.startDate());
        request.setEndDate(payload.endDate());
        request.setDays(days);
        request.setHalfDay(payload.halfDay());
        request.setReason(payload.reason().trim());
        request.setStatus(HrLeaveRequest.PENDING);
        requestMapper.insert(request);

        Long approvalId = approvalService.start(BIZ_TYPE, request.getId(), request.getCode(),
                "请假申请：" + type.getName() + " " + payload.startDate() + "~" + payload.endDate(),
                BigDecimal.ZERO, leavePayloadOf(request));
        if (approvalId == null) {
            request.setStatus(HrLeaveRequest.APPROVED);
        } else {
            request.setApprovalInstanceId(approvalId);
        }
        requestMapper.updateById(request);
        if (approvalId == null) {
            recalculateAttendance(request);
        }
        return toView(request, userMapper.selectById(userId));
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!BIZ_TYPE.equals(event.bizType())) {
            return;
        }
        HrLeaveRequest request = requestMapper.selectById(event.bizId());
        if (request == null || !HrLeaveRequest.PENDING.equals(request.getStatus())) {
            return;
        }
        request.setStatus(event.approved() ? HrLeaveRequest.APPROVED : HrLeaveRequest.REJECTED);
        requestMapper.updateById(request);
        if (event.approved()) {
            recalculateAttendance(request);
        }
    }

    @Transactional
    public void cancel(Long userId, Long id) {
        HrLeaveRequest request = requestMapper.selectById(id);
        if (request == null || !userId.equals(request.getUserId())) {
            throw BizException.notFound("请假申请不存在");
        }
        if (!HrLeaveRequest.PENDING.equals(request.getStatus())
                && !HrLeaveRequest.APPROVED.equals(request.getStatus())) {
            throw BizException.conflict("当前状态不可撤销");
        }
        boolean wasApproved = HrLeaveRequest.APPROVED.equals(request.getStatus());
        request.setStatus(HrLeaveRequest.CANCELLED);
        requestMapper.updateById(request);
        approvalService.cancel(BIZ_TYPE, id);
        if (wasApproved) {
            recalculateAttendance(request);
        }
    }

    private String leavePayloadOf(HrLeaveRequest request) {
        try {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            map.put("请假类型", request.getTypeName());
            map.put("开始日期", request.getStartDate().toString());
            map.put("结束日期", request.getEndDate().toString());
            map.put("请假时长（天）", request.getDays() == null ? "0" : request.getDays().stripTrailingZeros().toPlainString());
            map.put("请假时段", "AM".equals(request.getHalfDay()) ? "上午半天"
                    : "PM".equals(request.getHalfDay()) ? "下午半天" : "全天");
            map.put("请假理由", request.getReason());
            return objectMapper.writeValueAsString(map);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 请假审批/撤销后重算已过去日期（含今天）的考勤日结果，避免工资单沿用旧的旷工/缺卡记录。 */
    private void recalculateAttendance(HrLeaveRequest request) {
        if (request.getUserId() == null || request.getStartDate() == null || request.getEndDate() == null) {
            return;
        }
        LocalDate end = request.getEndDate().isAfter(LocalDate.now()) ? LocalDate.now() : request.getEndDate();
        if (request.getStartDate().isAfter(end)) {
            return;
        }
        attendanceDayService.recalculateRange(request.getUserId(), request.getStartDate(), end);
    }

    /**
     * Approved leave workdays overlapping the given month, used by the
     * attendance aggregator.
     */
    public BigDecimal approvedDaysInMonth(Long userId, int year, int month) {
        LocalDate monthStart = LocalDate.of(year, month, 1);
        LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());
        List<HrLeaveRequest> requests = requestMapper.selectList(
                Wrappers.<HrLeaveRequest>lambdaQuery()
                        .eq(HrLeaveRequest::getUserId, userId)
                        .eq(HrLeaveRequest::getStatus, HrLeaveRequest.APPROVED)
                        .le(HrLeaveRequest::getStartDate, monthEnd)
                        .ge(HrLeaveRequest::getEndDate, monthStart));
        BigDecimal total = ZERO;
        for (HrLeaveRequest request : requests) {
            if (org.springframework.util.StringUtils.hasText(request.getHalfDay())) {
                total = total.add(new BigDecimal("0.5"));
                continue;
            }
            LocalDate start = request.getStartDate().isBefore(monthStart) ? monthStart : request.getStartDate();
            LocalDate end = request.getEndDate().isAfter(monthEnd) ? monthEnd : request.getEndDate();
            total = total.add(workdays(start, end));
        }
        return total;
    }

    private BigDecimal workdays(LocalDate start, LocalDate end) {
        int days = 0;
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            if (settingService.isWorkday(date)) {
                days++;
            }
        }
        return BigDecimal.valueOf(days).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal usedDays(Long userId, Long typeId, int year) {
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);
        return requestMapper.selectList(Wrappers.<HrLeaveRequest>lambdaQuery()
                        .eq(HrLeaveRequest::getUserId, userId)
                        .eq(HrLeaveRequest::getTypeId, typeId)
                        .in(HrLeaveRequest::getStatus, HrLeaveRequest.PENDING, HrLeaveRequest.APPROVED)
                        .between(HrLeaveRequest::getStartDate, start, end))
                .stream()
                .map(HrLeaveRequest::getDays)
                .filter(java.util.Objects::nonNull)
                .reduce(ZERO, BigDecimal::add);
    }

    private void ensureDefaultTypes() {
        Long count = typeMapper.selectCount(Wrappers.<HrLeaveType>lambdaQuery());
        if (count != null && count > 0) {
            return;
        }
        createType("ANNUAL", "年假", new BigDecimal("5.0"), 1);
        createType("SICK", "病假", null, 2);
        createType("PERSONAL", "事假", null, 3);
        createType("COMP", "调休", null, 4);
    }

    private void createType(String code, String name, BigDecimal quota, int sort) {
        HrLeaveType type = new HrLeaveType();
        type.setCode(code);
        type.setName(name);
        type.setAnnualQuotaDays(quota);
        type.setStatus(1);
        type.setSort(sort);
        typeMapper.insert(type);
    }

    private static String nextCode() {
        return "LV" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private LeaveRequestView toView(HrLeaveRequest request, SysUser user) {
        return new LeaveRequestView(request.getId(), request.getCode(), request.getUserId(),
                user == null ? null : user.getUsername(),
                user == null ? null : user.getRealName(),
                request.getTypeId(), request.getTypeName(), request.getStartDate(),
                request.getEndDate(), request.getDays(), request.getHalfDay(), request.getReason(),
                request.getStatus(), request.getCreatedAt());
    }
}
