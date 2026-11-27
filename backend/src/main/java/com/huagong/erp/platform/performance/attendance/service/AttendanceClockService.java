package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.dto.ClockRequest;
import com.huagong.erp.platform.performance.attendance.dto.ClockStatusView;
import com.huagong.erp.platform.performance.attendance.dto.ClockView;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceSetting;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceClockMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AttendanceClockService {

    private final HrAttendanceClockMapper clockMapper;
    private final AttendanceSettingService settingService;

    public ClockStatusView status(Long userId, String ip, String ssid, String bssid) {
        HrAttendanceSetting setting = settingService.getOrCreate();
        LocalDate today = LocalDate.now();
        boolean workday = settingService.isWorkday(today);
        NetworkMatch network = match(setting, ip, ssid, bssid);
        List<HrAttendanceClock> records = clockMapper.selectList(
                Wrappers.<HrAttendanceClock>lambdaQuery()
                        .eq(HrAttendanceClock::getUserId, userId)
                        .eq(HrAttendanceClock::getWorkDate, today)
                        .orderByAsc(HrAttendanceClock::getClockTime));
        boolean hasIn = records.stream()
                .anyMatch(item -> HrAttendanceClock.IN.equals(item.getClockType()));
        boolean hasOut = records.stream()
                .anyMatch(item -> HrAttendanceClock.OUT.equals(item.getClockType()));
        return new ClockStatusView(today, workday, settingService.holidayName(today),
                network.matched(), network.label(), setting.getCompanyNetworkName(),
                setting.getWorkStart(), setting.getWorkEnd(), setting.getFlexMinutes(),
                workday && !hasIn, workday && hasIn && !hasOut,
                records.stream().map(this::toView).toList());
    }

    @Transactional
    public ClockView clock(Long userId, ClockRequest request, String ip) {
        LocalDate today = LocalDate.now();
        if (!settingService.isWorkday(today)) {
            throw BizException.badRequest("今天不是法定工作日，无需打卡");
        }
        HrAttendanceClock exists = clockMapper.selectOne(Wrappers.<HrAttendanceClock>lambdaQuery()
                .eq(HrAttendanceClock::getUserId, userId)
                .eq(HrAttendanceClock::getWorkDate, today)
                .eq(HrAttendanceClock::getClockType, request.clockType())
                .last("limit 1"));
        if (exists != null) {
            throw BizException.conflict(HrAttendanceClock.IN.equals(request.clockType())
                    ? "今天已经上班打卡" : "今天已经下班打卡");
        }

        HrAttendanceSetting setting = settingService.getOrCreate();
        NetworkMatch network = match(setting, ip, request.wifiSsid(), request.wifiBssid());
        boolean field = !network.matched();
        if (field && !StringUtils.hasText(request.reason())) {
            throw BizException.badRequest("未连接公司 Wi-Fi，请填写外勤理由后再打卡");
        }

        LocalDateTime now = LocalDateTime.now();
        HrAttendanceClock clock = new HrAttendanceClock();
        clock.setUserId(userId);
        clock.setWorkDate(today);
        clock.setClockType(request.clockType());
        clock.setClockTime(now);
        clock.setMethod(field ? HrAttendanceClock.METHOD_FIELD : HrAttendanceClock.METHOD_COMPANY);
        clock.setSourceIp(truncate(ip, 64));
        clock.setWifiSsid(truncate(request.wifiSsid(), 100));
        clock.setWifiBssid(truncate(request.wifiBssid(), 64));
        clock.setReason(truncate(request.reason(), 500));
        clock.setStatus(field ? HrAttendanceClock.STATUS_FIELD : status(setting, request.clockType(), now.toLocalTime()));
        clockMapper.insert(clock);
        return toView(clock);
    }

    public List<ClockView> myClocks(Long userId, String month) {
        YearMonth ym;
        try {
            ym = StringUtils.hasText(month) ? YearMonth.parse(month) : YearMonth.now();
        } catch (Exception ex) {
            throw BizException.badRequest("月份格式应为 YYYY-MM");
        }
        return clockMapper.selectList(Wrappers.<HrAttendanceClock>lambdaQuery()
                        .eq(HrAttendanceClock::getUserId, userId)
                        .between(HrAttendanceClock::getWorkDate, ym.atDay(1), ym.atEndOfMonth())
                        .orderByDesc(HrAttendanceClock::getClockTime))
                .stream().map(this::toView).toList();
    }

    private static String status(HrAttendanceSetting setting, String clockType, LocalTime time) {
        if (HrAttendanceClock.IN.equals(clockType)) {
            LocalTime latest = setting.getWorkStart().plusMinutes(
                    setting.getFlexMinutes() == null ? 0 : setting.getFlexMinutes());
            return time.isAfter(latest) ? HrAttendanceClock.STATUS_LATE : HrAttendanceClock.STATUS_NORMAL;
        }
        return time.isBefore(setting.getWorkEnd())
                ? HrAttendanceClock.STATUS_EARLY : HrAttendanceClock.STATUS_NORMAL;
    }

    private static NetworkMatch match(HrAttendanceSetting setting, String ip, String ssid, String bssid) {
        if (StringUtils.hasText(bssid) && contains(setting.getAllowedBssids(), bssid)) {
            return new NetworkMatch(true, "公司 Wi-Fi（BSSID）");
        }
        if (StringUtils.hasText(ssid) && contains(setting.getAllowedSsids(), ssid)) {
            return new NetworkMatch(true, "公司 Wi-Fi（SSID）");
        }
        if (StringUtils.hasText(ip) && StringUtils.hasText(setting.getAllowedIpCidrs())) {
            for (String cidr : setting.getAllowedIpCidrs().split("[,;\\s]+")) {
                if (!StringUtils.hasText(cidr)) {
                    continue;
                }
                try {
                    if (new IpAddressMatcher(cidr.trim()).matches(ip)) {
                        return new NetworkMatch(true, "公司网络（IP）");
                    }
                } catch (IllegalArgumentException ignored) {
                    // Ignore malformed CIDR entries; admin UI shows the raw list.
                }
            }
        }
        return new NetworkMatch(false, "外勤网络");
    }

    private static boolean contains(String csv, String value) {
        if (!StringUtils.hasText(csv) || !StringUtils.hasText(value)) {
            return false;
        }
        for (String item : csv.split("[,;\\s]+")) {
            if (item.trim().equalsIgnoreCase(value.trim())) {
                return true;
            }
        }
        return false;
    }

    private ClockView toView(HrAttendanceClock clock) {
        return new ClockView(clock.getId(), clock.getWorkDate(), clock.getClockType(),
                clock.getClockTime(), clock.getMethod(), clock.getStatus(),
                clock.getReason(), clock.getWifiSsid());
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private record NetworkMatch(boolean matched, String label) {
    }
}
