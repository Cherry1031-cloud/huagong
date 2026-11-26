package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceQuery;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceRequest;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceView;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendance;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AttendanceService {

    private static final BigDecimal DEFAULT_STANDARD_DAYS = new BigDecimal("21.75");

    private final HrAttendanceMapper attendanceMapper;
    private final SysUserMapper userMapper;

    public PageResult<AttendanceView> page(AttendanceQuery query) {
        String period = StringUtils.hasText(query.getPeriod()) ? query.getPeriod() : YearMonth.now().toString();
        var wrapper = Wrappers.<HrAttendance>lambdaQuery().eq(HrAttendance::getPeriod, period);
        if (query.getUserId() != null) {
            wrapper.eq(HrAttendance::getUserId, query.getUserId());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            Set<Long> userIds = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                            .and(w -> w.like(SysUser::getUsername, keyword).or().like(SysUser::getRealName, keyword)))
                    .stream().map(SysUser::getId).collect(Collectors.toSet());
            if (userIds.isEmpty()) {
                return new PageResult<>(List.of(), 0, query.getCurrent(), query.getSize());
            }
            wrapper.in(HrAttendance::getUserId, userIds);
        }
        wrapper.orderByAsc(HrAttendance::getUserId).orderByDesc(HrAttendance::getId);
        Page<HrAttendance> page = attendanceMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public HrAttendance find(String period, Long userId) {
        return attendanceMapper.selectOne(Wrappers.<HrAttendance>lambdaQuery()
                .eq(HrAttendance::getPeriod, period)
                .eq(HrAttendance::getUserId, userId)
                .last("limit 1"));
    }

    @Transactional
    public Long create(AttendanceRequest request) {
        ensureUser(request.userId());
        ensureUnique(request.period(), request.userId(), null);
        HrAttendance attendance = new HrAttendance();
        apply(attendance, request);
        attendanceMapper.insert(attendance);
        return attendance.getId();
    }

    @Transactional
    public void update(Long id, AttendanceRequest request) {
        HrAttendance attendance = require(id);
        ensureUser(request.userId());
        ensureUnique(request.period(), request.userId(), id);
        apply(attendance, request);
        attendanceMapper.updateById(attendance);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        attendanceMapper.deleteById(id);
    }

    private void apply(HrAttendance attendance, AttendanceRequest request) {
        attendance.setPeriod(request.period());
        attendance.setUserId(request.userId());
        BigDecimal standard = request.standardDays() == null
                ? DEFAULT_STANDARD_DAYS : request.standardDays();
        attendance.setStandardDays(standard);
        BigDecimal actual = request.attendanceDays() == null ? standard : request.attendanceDays();
        attendance.setAttendanceDays(actual);
        attendance.setLeaveDays(nz(request.leaveDays()));
        BigDecimal absent = request.absentDays();
        if (absent == null) {
            absent = standard.subtract(actual).max(BigDecimal.ZERO);
        }
        attendance.setAbsentDays(absent);
        attendance.setOvertimeHours(nz(request.overtimeHours()));
        attendance.setLateCount(request.lateCount() == null ? 0 : request.lateCount());
        attendance.setRemark(request.remark());
    }

    private void ensureUser(Long userId) {
        if (userMapper.selectById(userId) == null) {
            throw BizException.badRequest("员工不存在");
        }
    }

    private void ensureUnique(String period, Long userId, Long excludeId) {
        Long count = attendanceMapper.selectCount(Wrappers.<HrAttendance>lambdaQuery()
                .eq(HrAttendance::getPeriod, period)
                .eq(HrAttendance::getUserId, userId)
                .ne(excludeId != null, HrAttendance::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("该员工本月考勤已存在");
        }
    }

    private HrAttendance require(Long id) {
        HrAttendance attendance = attendanceMapper.selectById(id);
        if (attendance == null) {
            throw BizException.notFound("考勤记录不存在");
        }
        return attendance;
    }

    private List<AttendanceView> toViews(List<HrAttendance> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = records.stream().map(HrAttendance::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysUser> users = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, user -> user));
        return records.stream().map(record -> {
            SysUser user = users.get(record.getUserId());
            return new AttendanceView(record.getId(), record.getPeriod(), record.getUserId(),
                    user == null ? null : user.getUsername(), user == null ? null : user.getRealName(),
                    record.getStandardDays(), record.getAttendanceDays(), record.getLeaveDays(),
                    record.getAbsentDays(), record.getOvertimeHours(), record.getLateCount(),
                    record.getRemark(), record.getCreatedAt());
        }).toList();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
