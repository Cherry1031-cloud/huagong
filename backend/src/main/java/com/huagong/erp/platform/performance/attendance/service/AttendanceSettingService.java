package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceSettingRequest;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceSettingView;
import com.huagong.erp.platform.performance.attendance.dto.HolidayRequest;
import com.huagong.erp.platform.performance.attendance.dto.HolidayView;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceSetting;
import com.huagong.erp.platform.performance.attendance.entity.HrHoliday;
import com.huagong.erp.platform.performance.attendance.entity.HrShift;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceGroupMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceSettingMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrHolidayMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrShiftMapper;
import com.huagong.erp.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AttendanceSettingService {

    private static final LocalTime DEFAULT_START = LocalTime.of(9, 0);
    private static final LocalTime DEFAULT_END = LocalTime.of(18, 0);

    private final HrAttendanceSettingMapper settingMapper;
    private final HrHolidayMapper holidayMapper;
    private final HrAttendanceGroupMapper groupMapper;
    private final HrShiftMapper shiftMapper;

    public AttendanceSettingView view() {
        return toView(getOrCreate());
    }

    @Transactional
    public AttendanceSettingView update(AttendanceSettingRequest request) {
        if (!request.workStart().isBefore(request.workEnd())) {
            throw BizException.badRequest("上班时间必须早于下班时间");
        }
        HrAttendanceSetting setting = getOrCreate();
        setting.setWorkStart(request.workStart());
        setting.setWorkEnd(request.workEnd());
        setting.setFlexMinutes(request.flexMinutes());
        setting.setCompanyNetworkName(trimToNull(request.companyNetworkName()));
        setting.setAllowedIpCidrs(trimToNull(request.allowedIpCidrs()));
        setting.setAllowedSsids(trimToNull(request.allowedSsids()));
        setting.setAllowedBssids(trimToNull(request.allowedBssids()));
        settingMapper.updateById(setting);
        syncDefaultGroup(setting);
        return toView(setting);
    }

    /**
     * Keeps the legacy setting page compatible with the new attendance group
     * model: edits are mirrored to the default group and the seeded shift.
     */
    private void syncDefaultGroup(HrAttendanceSetting setting) {
        HrAttendanceGroup group = groupMapper.selectOne(Wrappers.<HrAttendanceGroup>lambdaQuery()
                .eq(HrAttendanceGroup::getIsDefault, true)
                .orderByAsc(HrAttendanceGroup::getId)
                .last("limit 1"));
        if (group == null) {
            return;
        }
        group.setAllowedIpCidrs(trimToNull(setting.getAllowedIpCidrs()));
        group.setWifiSsids(trimToNull(setting.getAllowedSsids()));
        group.setWifiBssids(trimToNull(setting.getAllowedBssids()));
        groupMapper.updateById(group);
        if (Long.valueOf(1L).equals(group.getShiftId())) {
            HrShift shift = shiftMapper.selectById(1L);
            if (shift != null) {
                shift.setWorkStart(setting.getWorkStart());
                shift.setWorkEnd(setting.getWorkEnd());
                shift.setFlexStartMinutes(setting.getFlexMinutes());
                shiftMapper.updateById(shift);
            }
        }
    }

    public HrAttendanceSetting getOrCreate() {
        HrAttendanceSetting setting = settingMapper.selectOne(
                Wrappers.<HrAttendanceSetting>lambdaQuery()
                        .eq(HrAttendanceSetting::getTenantId, TenantContext.getOrDefault())
                        .last("limit 1"));
        if (setting != null) {
            return setting;
        }
        setting = new HrAttendanceSetting();
        setting.setWorkStart(DEFAULT_START);
        setting.setWorkEnd(DEFAULT_END);
        setting.setFlexMinutes(30);
        setting.setCompanyNetworkName("公司 Wi-Fi");
        try {
            settingMapper.insert(setting);
            return setting;
        } catch (DuplicateKeyException ex) {
            return settingMapper.selectOne(Wrappers.<HrAttendanceSetting>lambdaQuery()
                    .eq(HrAttendanceSetting::getTenantId, TenantContext.getOrDefault())
                    .last("limit 1"));
        }
    }

    public boolean isWorkday(LocalDate date) {
        HrHoliday holiday = holidayMapper.selectOne(Wrappers.<HrHoliday>lambdaQuery()
                .eq(HrHoliday::getHolidayDate, date)
                .last("limit 1"));
        if (holiday != null) {
            return HrHoliday.WORKDAY.equals(holiday.getType());
        }
        DayOfWeek day = date.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY;
    }

    public String holidayName(LocalDate date) {
        HrHoliday holiday = holidayMapper.selectOne(Wrappers.<HrHoliday>lambdaQuery()
                .eq(HrHoliday::getHolidayDate, date)
                .last("limit 1"));
        return holiday == null ? null : holiday.getName();
    }

    public List<HolidayView> holidays(int year) {
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);
        return holidayMapper.selectList(Wrappers.<HrHoliday>lambdaQuery()
                        .between(HrHoliday::getHolidayDate, start, end)
                        .orderByAsc(HrHoliday::getHolidayDate))
                .stream().map(this::toView).toList();
    }

    @Transactional
    public Long createHoliday(HolidayRequest request) {
        Long exists = holidayMapper.selectCount(Wrappers.<HrHoliday>lambdaQuery()
                .eq(HrHoliday::getHolidayDate, request.holidayDate()));
        if (exists != null && exists > 0) {
            throw BizException.conflict("该日期已配置");
        }
        HrHoliday holiday = new HrHoliday();
        holiday.setHolidayDate(request.holidayDate());
        holiday.setName(request.name().trim());
        holiday.setType(request.type());
        holidayMapper.insert(holiday);
        return holiday.getId();
    }

    @Transactional
    public void deleteHoliday(Long id) {
        holidayMapper.deleteById(id);
    }

    private AttendanceSettingView toView(HrAttendanceSetting setting) {
        return new AttendanceSettingView(
                setting.getWorkStart(), setting.getWorkEnd(), setting.getFlexMinutes(),
                setting.getCompanyNetworkName(), setting.getAllowedIpCidrs(),
                setting.getAllowedSsids(), setting.getAllowedBssids());
    }

    private HolidayView toView(HrHoliday holiday) {
        return new HolidayView(holiday.getId(), holiday.getHolidayDate(),
                holiday.getName(), holiday.getType());
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
