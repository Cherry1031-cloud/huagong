package com.huagong.erp.platform.performance.leave.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceSettingService;
import com.huagong.erp.platform.performance.leave.dto.LeaveRequestPayload;
import com.huagong.erp.platform.performance.leave.dto.LeaveRequestView;
import com.huagong.erp.platform.performance.leave.dto.LeaveTypeView;
import com.huagong.erp.platform.performance.leave.entity.HrLeaveRequest;
import com.huagong.erp.platform.performance.leave.entity.HrLeaveType;
import com.huagong.erp.platform.performance.leave.mapper.HrLeaveRequestMapper;
import com.huagong.erp.platform.performance.leave.mapper.HrLeaveTypeMapper;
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
    private final ApprovalService approvalService;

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
        Page<HrLeaveRequest> page = requestMapper.selectPage(query.toPage(),
                Wrappers.<HrLeaveRequest>lambdaQuery()
                        .eq(HrLeaveRequest::getUserId, userId)
                        .orderByDesc(HrLeaveRequest::getCreatedAt)
                        .orderByDesc(HrLeaveRequest::getId));
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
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
        BigDecimal days = workdays(payload.startDate(), payload.endDate());
        if (days.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("请假区间内没有工作日");
        }

        Long overlap = requestMapper.selectCount(Wrappers.<HrLeaveRequest>lambdaQuery()
                .eq(HrLeaveRequest::getUserId, userId)
                .in(HrLeaveRequest::getStatus, HrLeaveRequest.PENDING, HrLeaveRequest.APPROVED)
                .le(HrLeaveRequest::getStartDate, payload.endDate())
                .ge(HrLeaveRequest::getEndDate, payload.startDate()));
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
        request.setReason(payload.reason().trim());
        request.setStatus(HrLeaveRequest.PENDING);
        requestMapper.insert(request);

        Long approvalId = approvalService.start(BIZ_TYPE, request.getId(), request.getCode(),
                "请假申请：" + type.getName() + " " + payload.startDate() + "~" + payload.endDate(),
                BigDecimal.ZERO, null);
        if (approvalId == null) {
            request.setStatus(HrLeaveRequest.APPROVED);
        } else {
            request.setApprovalInstanceId(approvalId);
        }
        requestMapper.updateById(request);
        return toView(request);
    }

    @EventListener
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

    private LeaveRequestView toView(HrLeaveRequest request) {
        return new LeaveRequestView(request.getId(), request.getCode(), request.getTypeId(),
                request.getTypeName(), request.getStartDate(), request.getEndDate(),
                request.getDays(), request.getReason(), request.getStatus(), request.getCreatedAt());
    }
}
