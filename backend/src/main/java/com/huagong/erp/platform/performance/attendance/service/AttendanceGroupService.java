package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.dto.ClockLocation;
import com.huagong.erp.platform.performance.attendance.dto.GroupRequest;
import com.huagong.erp.platform.performance.attendance.dto.GroupView;
import com.huagong.erp.platform.performance.attendance.dto.ShiftRequest;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroupMember;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceSetting;
import com.huagong.erp.platform.performance.attendance.entity.HrShift;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceGroupMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceGroupMemberMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceGroupService {

    private static final List<String> VALID_METHODS = List.of(
            HrAttendanceGroup.METHOD_WIFI, HrAttendanceGroup.METHOD_LOCATION, HrAttendanceGroup.METHOD_FIELD);

    private final HrAttendanceGroupMapper groupMapper;
    private final HrAttendanceGroupMemberMapper memberMapper;
    private final AttendanceSettingService settingService;
    private final ShiftService shiftService;
    private final ObjectMapper objectMapper;

    public List<GroupView> list() {
        return groupMapper.selectList(Wrappers.<HrAttendanceGroup>lambdaQuery()
                        .orderByDesc(HrAttendanceGroup::getIsDefault)
                        .orderByAsc(HrAttendanceGroup::getSort)
                        .orderByAsc(HrAttendanceGroup::getId))
                .stream().map(this::toView).toList();
    }

    public GroupView getView(Long id) {
        return toView(require(id));
    }

    public HrAttendanceGroup require(Long id) {
        HrAttendanceGroup group = id == null ? null : groupMapper.selectById(id);
        if (group == null) {
            throw BizException.notFound("考勤组不存在");
        }
        return group;
    }

    @Transactional
    public GroupView create(GroupRequest request) {
        ensureNameUnique(request.name().trim(), null);
        HrAttendanceGroup group = new HrAttendanceGroup();
        apply(group, request);
        validateConfig(group);
        boolean first = groupMapper.selectCount(Wrappers.<HrAttendanceGroup>lambdaQuery()) == 0;
        boolean makeDefault = Boolean.TRUE.equals(request.isDefault()) || first;
        if (makeDefault) {
            clearDefault(null);
        }
        group.setIsDefault(makeDefault);
        groupMapper.insert(group);
        syncMembers(group.getId(), request.userIds());
        return toView(group);
    }

    @Transactional
    public GroupView update(Long id, GroupRequest request) {
        HrAttendanceGroup group = require(id);
        ensureNameUnique(request.name().trim(), id);
        apply(group, request);
        validateConfig(group);
        boolean makeDefault = Boolean.TRUE.equals(request.isDefault());
        if (makeDefault) {
            clearDefault(id);
            group.setIsDefault(true);
        } else if (Boolean.TRUE.equals(group.getIsDefault())) {
            // Keep at least one default group; if another group is default now, step down.
            Long otherDefault = groupMapper.selectCount(Wrappers.<HrAttendanceGroup>lambdaQuery()
                    .eq(HrAttendanceGroup::getIsDefault, true)
                    .ne(HrAttendanceGroup::getId, id));
            if (otherDefault != null && otherDefault > 0) {
                group.setIsDefault(false);
            }
        }
        groupMapper.updateById(group);
        syncMembers(group.getId(), request.userIds());
        return toView(group);
    }

    @Transactional
    public void delete(Long id) {
        HrAttendanceGroup group = require(id);
        if (Boolean.TRUE.equals(group.getIsDefault())) {
            throw BizException.conflict("默认考勤组不能删除");
        }
        memberMapper.deleteByGroupId(id);
        groupMapper.deleteById(id);
    }

    /**
     * Resolves the attendance group for an employee: explicit membership first,
     * then the default group, then an auto-created default group.
     */
    @Transactional
    public HrAttendanceGroup getUserGroup(Long userId) {
        if (userId != null) {
            HrAttendanceGroupMember member = memberMapper.selectOne(
                    Wrappers.<HrAttendanceGroupMember>lambdaQuery()
                            .eq(HrAttendanceGroupMember::getUserId, userId)
                            .last("limit 1"));
            if (member != null) {
                HrAttendanceGroup group = groupMapper.selectById(member.getGroupId());
                if (group != null && Integer.valueOf(1).equals(group.getStatus())) {
                    return group;
                }
            }
        }
        HrAttendanceGroup group = groupMapper.selectOne(Wrappers.<HrAttendanceGroup>lambdaQuery()
                .eq(HrAttendanceGroup::getIsDefault, true)
                .eq(HrAttendanceGroup::getStatus, 1)
                .orderByAsc(HrAttendanceGroup::getId)
                .last("limit 1"));
        if (group != null) {
            return group;
        }
        group = groupMapper.selectOne(Wrappers.<HrAttendanceGroup>lambdaQuery()
                .eq(HrAttendanceGroup::getStatus, 1)
                .orderByAsc(HrAttendanceGroup::getSort)
                .orderByAsc(HrAttendanceGroup::getId)
                .last("limit 1"));
        if (group != null) {
            return group;
        }
        return createDefaultGroup();
    }

    public List<Long> memberIds(Long groupId) {
        return memberMapper.selectList(Wrappers.<HrAttendanceGroupMember>lambdaQuery()
                        .eq(HrAttendanceGroupMember::getGroupId, groupId))
                .stream().map(HrAttendanceGroupMember::getUserId).toList();
    }

    public Set<String> methods(HrAttendanceGroup group) {
        Set<String> methods = new LinkedHashSet<>();
        if (group == null || !StringUtils.hasText(group.getClockMethods())) {
            methods.add(HrAttendanceGroup.METHOD_WIFI);
            methods.add(HrAttendanceGroup.METHOD_FIELD);
            return methods;
        }
        for (String item : group.getClockMethods().split("[,;\\s]+")) {
            String value = item.trim().toUpperCase();
            if (VALID_METHODS.contains(value)) {
                methods.add(value);
            }
        }
        if (methods.isEmpty()) {
            methods.add(HrAttendanceGroup.METHOD_WIFI);
        }
        return methods;
    }

    public List<ClockLocation> locations(HrAttendanceGroup group) {
        if (group == null || !StringUtils.hasText(group.getLocations())) {
            return List.of();
        }
        try {
            ClockLocation[] arr = objectMapper.readValue(group.getLocations(), ClockLocation[].class);
            return arr == null ? List.of() : List.of(arr);
        } catch (Exception ex) {
            log.warn("invalid attendance group locations json, groupId={}: {}", group.getId(), ex.getMessage());
            return List.of();
        }
    }

    private void validateConfig(HrAttendanceGroup group) {
        Set<String> methods = methods(group);
        if (methods.contains(HrAttendanceGroup.METHOD_WIFI)) {
            if (!StringUtils.hasText(group.getWifiSsids())
                    && !StringUtils.hasText(group.getWifiBssids())
                    && !StringUtils.hasText(group.getAllowedIpCidrs())) {
                throw BizException.badRequest("开启 Wi-Fi 打卡时，请至少填写允许的 SSID、BSSID 或出口 IP");
            }
            if (StringUtils.hasText(group.getWifiBssids())) {
                for (String item : group.getWifiBssids().split("[,;，；\\n]+")) {
                    String value = item.trim();
                    if (value.isEmpty()) {
                        continue;
                    }
                    if (!value.matches("(?i)([0-9a-f]{2}[:-]){5}[0-9a-f]{2}")) {
                        throw BizException.badRequest("BSSID 格式不正确：" + value + "（应为 AA:BB:CC:DD:EE:FF）");
                    }
                }
            }
            if (StringUtils.hasText(group.getAllowedIpCidrs())) {
                for (String item : group.getAllowedIpCidrs().split("[,;，；\\s]+")) {
                    String value = item.trim();
                    if (value.isEmpty()) {
                        continue;
                    }
                    try {
                        new IpAddressMatcher(value);
                    } catch (IllegalArgumentException ex) {
                        throw BizException.badRequest("出口 IP/CIDR 格式不正确：" + value);
                    }
                }
            }
        }
        if (methods.contains(HrAttendanceGroup.METHOD_LOCATION)
                && !StringUtils.hasText(group.getLocations())) {
            throw BizException.badRequest("开启定位打卡时，请至少配置一个打卡地点");
        }
        if (Boolean.TRUE.equals(group.getLateDeductEnabled())) {
            if (!StringUtils.hasText(group.getLateDeductMode())
                    || !List.of("PER_TIME", "PER_MINUTE").contains(group.getLateDeductMode())) {
                throw BizException.badRequest("请选择迟到扣款方式");
            }
            if (group.getLateDeductAmount() == null || group.getLateDeductAmount().signum() <= 0) {
                throw BizException.badRequest("请填写大于 0 的迟到扣款金额");
            }
        }
    }

    private void apply(HrAttendanceGroup group, GroupRequest request) {
        group.setName(request.name().trim());
        group.setShiftId(request.shiftId());
        group.setClockMethods(normalizeMethods(request.clockMethods()));
        group.setWifiSsids(trimToNull(request.wifiSsids()));
        group.setWifiBssids(trimToNull(request.wifiBssids()));
        group.setAllowedIpCidrs(trimToNull(request.allowedIpCidrs()));
        group.setLocations(writeLocations(request.locations()));
        group.setFieldEnabled(request.fieldEnabled() == null || request.fieldEnabled());
        group.setFieldNeedReason(request.fieldNeedReason() == null || request.fieldNeedReason());
        group.setLateGraceMinutes(request.lateGraceMinutes() == null ? 0 : request.lateGraceMinutes());
        group.setEarlyGraceMinutes(request.earlyGraceMinutes() == null ? 0 : request.earlyGraceMinutes());
        group.setLateDeductEnabled(Boolean.TRUE.equals(request.lateDeductEnabled()));
        group.setLateDeductMode(StringUtils.hasText(request.lateDeductMode())
                ? request.lateDeductMode().trim().toUpperCase() : "PER_TIME");
        group.setLateDeductAmount(request.lateDeductAmount() == null ? BigDecimal.ZERO : request.lateDeductAmount());
        group.setLateDeductFreeCount(request.lateDeductFreeCount() == null ? 0 : request.lateDeductFreeCount());
        group.setLateDeductCap(request.lateDeductCap() == null ? BigDecimal.ZERO : request.lateDeductCap());
        group.setOvertimeEnabled(request.overtimeEnabled() == null || request.overtimeEnabled());
        group.setOvertimeThresholdMinutes(
                request.overtimeThresholdMinutes() == null ? 30 : request.overtimeThresholdMinutes());
        group.setAllowMakeup(request.allowMakeup() == null || request.allowMakeup());
        group.setStatus(request.status() == null ? 1 : request.status());
        group.setSort(request.sort() == null ? 0 : request.sort());
    }

    private void clearDefault(Long excludeId) {
        groupMapper.update(null, Wrappers.<HrAttendanceGroup>lambdaUpdate()
                .set(HrAttendanceGroup::getIsDefault, false)
                .eq(HrAttendanceGroup::getIsDefault, true)
                .ne(excludeId != null, HrAttendanceGroup::getId, excludeId));
    }

    private void syncMembers(Long groupId, List<Long> userIds) {
        memberMapper.deleteByGroupId(groupId);
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        Set<Long> distinct = new LinkedHashSet<>(userIds);
        distinct.removeIf(java.util.Objects::isNull);
        for (Long userId : distinct) {
            memberMapper.deleteByUserId(userId);
            HrAttendanceGroupMember member = new HrAttendanceGroupMember();
            member.setGroupId(groupId);
            member.setUserId(userId);
            memberMapper.insert(member);
        }
    }

    private HrAttendanceGroup createDefaultGroup() {
        HrAttendanceSetting setting = settingService.getOrCreate();
        HrShift shift = shiftService.firstActive();
        if (shift == null) {
            ShiftRequest req = new ShiftRequest("标准班次", HrShift.TYPE_FLEX,
                    setting.getWorkStart() == null ? LocalTime.of(9, 0) : setting.getWorkStart(),
                    setting.getWorkEnd() == null ? LocalTime.of(18, 0) : setting.getWorkEnd(),
                    null, setting.getFlexMinutes() == null ? 0 : setting.getFlexMinutes(), 0,
                    "1,2,3,4,5", "#1677ff", 1, 0);
            shift = shiftService.require(shiftService.create(req).id());
        }
        HrAttendanceGroup group = new HrAttendanceGroup();
        group.setName("默认考勤组");
        group.setShiftId(shift.getId());
        group.setClockMethods("WIFI,FIELD");
        group.setWifiSsids(trimToNull(setting.getAllowedSsids()));
        group.setWifiBssids(trimToNull(setting.getAllowedBssids()));
        group.setAllowedIpCidrs(trimToNull(setting.getAllowedIpCidrs()));
        group.setFieldEnabled(true);
        group.setFieldNeedReason(true);
        group.setLateGraceMinutes(0);
        group.setEarlyGraceMinutes(0);
        group.setLateDeductEnabled(false);
        group.setLateDeductMode("PER_TIME");
        group.setLateDeductAmount(BigDecimal.ZERO);
        group.setLateDeductFreeCount(0);
        group.setLateDeductCap(BigDecimal.ZERO);
        group.setOvertimeEnabled(true);
        group.setOvertimeThresholdMinutes(30);
        group.setAllowMakeup(true);
        group.setIsDefault(true);
        group.setStatus(1);
        group.setSort(0);
        groupMapper.insert(group);
        return group;
    }

    private static String normalizeMethods(List<String> input) {
        if (input == null || input.isEmpty()) {
            return "WIFI,FIELD";
        }
        Set<String> values = input.stream()
                .filter(StringUtils::hasText)
                .map(item -> item.trim().toUpperCase())
                .filter(VALID_METHODS::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (values.isEmpty()) {
            throw BizException.badRequest("请至少选择一种打卡方式");
        }
        return String.join(",", values);
    }

    private String writeLocations(List<ClockLocation> input) {
        if (input == null || input.isEmpty()) {
            return null;
        }
        List<ClockLocation> cleaned = new ArrayList<>();
        for (ClockLocation loc : input) {
            if (loc == null || !StringUtils.hasText(loc.name())) {
                continue;
            }
            if (loc.latitude() == null || loc.longitude() == null) {
                throw BizException.badRequest("打卡地点需要填写经纬度");
            }
            cleaned.add(new ClockLocation(loc.name().trim(),
                    StringUtils.hasText(loc.address()) ? loc.address().trim() : null,
                    loc.latitude(), loc.longitude(), loc.radius() == null ? 200 : loc.radius()));
        }
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(cleaned);
        } catch (Exception ex) {
            throw BizException.badRequest("打卡地点格式不正确");
        }
    }

    private void ensureNameUnique(String name, Long excludeId) {
        Long count = groupMapper.selectCount(Wrappers.<HrAttendanceGroup>lambdaQuery()
                .eq(HrAttendanceGroup::getName, name)
                .ne(excludeId != null, HrAttendanceGroup::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("考勤组名称已存在");
        }
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private GroupView toView(HrAttendanceGroup group) {
        List<Long> userIds = memberIds(group.getId());
        String shiftName = null;
        if (group.getShiftId() != null) {
            HrShift shift = shiftService.get(group.getShiftId());
            shiftName = shift == null ? null : shift.getName();
        }
        return new GroupView(group.getId(), group.getName(), group.getShiftId(), shiftName,
                new ArrayList<>(methods(group)), group.getWifiSsids(), group.getWifiBssids(),
                group.getAllowedIpCidrs(), locations(group), group.getFieldEnabled(),
                group.getFieldNeedReason(), group.getLateGraceMinutes(), group.getEarlyGraceMinutes(),
                group.getLateDeductEnabled(), group.getLateDeductMode(), group.getLateDeductAmount(),
                group.getLateDeductFreeCount(), group.getLateDeductCap(),
                group.getOvertimeEnabled(), group.getOvertimeThresholdMinutes(), group.getAllowMakeup(),
                group.getIsDefault(), group.getStatus(), group.getSort(), userIds, userIds.size(),
                group.getCreatedAt());
    }
}
