package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.dto.ClockLocation;
import com.huagong.erp.platform.performance.attendance.dto.ClockRequest;
import com.huagong.erp.platform.performance.attendance.dto.ClockStatusView;
import com.huagong.erp.platform.performance.attendance.dto.ClockView;
import com.huagong.erp.platform.performance.attendance.dto.NextPunchView;
import com.huagong.erp.platform.performance.attendance.dto.SegmentView;
import com.huagong.erp.platform.performance.attendance.dto.ShiftSegment;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceDay;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.entity.HrHoliday;
import com.huagong.erp.platform.performance.attendance.entity.HrShift;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceClockMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrHolidayMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceClockService {

    private static final double EARTH_RADIUS_METERS = 6_371_000d;

    private final HrAttendanceClockMapper clockMapper;
    private final HrHolidayMapper holidayMapper;
    private final AttendanceSettingService settingService;
    private final AttendanceGroupService groupService;
    private final ShiftService shiftService;
    private final AttendanceDayService dayService;

    public ClockStatusView status(Long userId, String ip, String ssid, String bssid, Double latitude, Double longitude) {
        HrAttendanceGroup group = groupService.getUserGroup(userId);
        ShiftRule rule = shiftService.rule(group.getShiftId());
        LocalDate today = LocalDate.now();
        LocalTime nowTime = LocalTime.now();
        HrHoliday holiday = holidayMapper.selectOne(Wrappers.<HrHoliday>lambdaQuery()
                .eq(HrHoliday::getHolidayDate, today).last("limit 1"));
        boolean workday = holiday != null
                ? HrHoliday.WORKDAY.equals(holiday.getType())
                : rule.isWorkday(today.getDayOfWeek());
        String holidayName = holiday == null ? null : holiday.getName();

        List<HrAttendanceClock> records = clockMapper.selectList(Wrappers.<HrAttendanceClock>lambdaQuery()
                .eq(HrAttendanceClock::getUserId, userId)
                .eq(HrAttendanceClock::getWorkDate, today)
                .orderByAsc(HrAttendanceClock::getSlotNo)
                .orderByAsc(HrAttendanceClock::getClockTime));

        Set<String> methods = groupService.methods(group);
        NetworkMatch wifi = matchNetwork(group, ip, ssid, bssid);
        boolean wifiMatched = methods.contains(HrAttendanceGroup.METHOD_WIFI) && wifi.matched();
        List<ClockLocation> locations = groupService.locations(group);
        LocationMatch location = methods.contains(HrAttendanceGroup.METHOD_LOCATION)
                ? matchLocation(locations, latitude, longitude) : LocationMatch.none();
        boolean onCompanyNetwork = wifiMatched || location.matched();

        NextPunchView next = nextPunch(rule, records, nowTime);
        boolean canPunch = next != null && Integer.valueOf(1).equals(group.getStatus());
        List<SegmentView> segments = segmentViews(rule, group, records, workday, nowTime);

        HrAttendanceDay day = dayService.calculate(userId, today, false);

        String punchHint;
        if (!workday) {
            punchHint = (holidayName != null ? "今日" + holidayName + "，休息" : "今日休息")
                    + (next != null ? "；如需加班可直接打卡，工时将计入加班" : "（今日加班打卡已完成）");
        } else if (next == null) {
            punchHint = "今日已完成打卡";
        } else if (onCompanyNetwork) {
            punchHint = "已进入打卡范围，可直接打卡";
        } else if (Boolean.TRUE.equals(group.getFieldEnabled())) {
            punchHint = Boolean.TRUE.equals(group.getFieldNeedReason())
                    ? "当前不在打卡范围，打卡需填写外勤理由" : "当前不在打卡范围，将记录为外勤";
        } else {
            punchHint = "当前不在打卡范围，无法打卡";
        }

        HrShift shift = rule.shiftId() == null ? null : shiftService.get(rule.shiftId());
        String shiftName = shift == null ? "默认班次" : shift.getName();

        return new ClockStatusView(
                today, workday, holidayName,
                onCompanyNetwork,
                onCompanyNetwork ? (wifiMatched ? wifi.label() : location.label()) : "未在打卡范围",
                wifiMatched ? wifi.label() : null,
                rule.firstStart(), rule.lastEnd(), rule.flexStartMinutes(),
                canPunch && HrAttendanceClock.IN.equals(next.clockType()),
                canPunch && HrAttendanceClock.OUT.equals(next.clockType()),
                records.stream().map(this::toView).toList(),
                group.getName(), shiftName, rule.shiftType(), segments, next,
                canPunch, punchHint,
                location.matched(), location.label(), locations,
                Boolean.TRUE.equals(group.getFieldEnabled()),
                Boolean.TRUE.equals(group.getFieldNeedReason()),
                Boolean.TRUE.equals(group.getAllowMakeup()),
                rule.free(),
                day.getStatus(), nz(day.getLateMinutes()), nz(day.getEarlyMinutes()),
                nz(day.getMissingCount()), nz(day.getOvertimeMinutes()));
    }

    @Transactional
    public ClockView clock(Long userId, ClockRequest request, String ip) {
        HrAttendanceGroup group = groupService.getUserGroup(userId);
        ShiftRule rule = shiftService.rule(group.getShiftId());
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();

        HrHoliday holiday = holidayMapper.selectOne(Wrappers.<HrHoliday>lambdaQuery()
                .eq(HrHoliday::getHolidayDate, today).last("limit 1"));
        boolean workday = holiday != null
                ? HrHoliday.WORKDAY.equals(holiday.getType())
                : rule.isWorkday(today.getDayOfWeek());
        // 非工作日允许加班打卡（上班/下班卡按顺序记录，日结中工时将自动计为加班且不算迟到/缺卡）。
        if (!Integer.valueOf(1).equals(group.getStatus())) {
            throw BizException.badRequest("考勤组已停用，无法打卡");
        }

        List<HrAttendanceClock> records = clockMapper.selectList(Wrappers.<HrAttendanceClock>lambdaQuery()
                .eq(HrAttendanceClock::getUserId, userId)
                .eq(HrAttendanceClock::getWorkDate, today));
        NextPunchView next = nextPunch(rule, records, now.toLocalTime());
        if (next == null) {
            throw BizException.conflict("今日已完成打卡");
        }
        if (request.slotNo() != null && request.slotNo() != next.slotNo()) {
            throw BizException.badRequest("打卡时段已变化，请刷新后重试");
        }
        if (!next.clockType().equals(request.clockType())) {
            // 重复提交已打过的类型按冲突处理；其余类型不符按参数错误提示刷新。
            boolean alreadyClocked = records.stream().anyMatch(record ->
                    request.clockType().equals(record.getClockType())
                            && (request.slotNo() == null || request.slotNo().equals(record.getSlotNo())));
            if (alreadyClocked) {
                throw BizException.conflict(HrAttendanceClock.IN.equals(request.clockType())
                        ? "该时段已经上班打卡" : "该时段已经下班打卡");
            }
            throw BizException.badRequest("当前应进行" + (next.label() == null ? "打卡" : next.label())
                    + "，请刷新后重试");
        }
        int slotNo = next.slotNo();
        String clockType = next.clockType();

        HrAttendanceClock exists = clockMapper.selectOne(Wrappers.<HrAttendanceClock>lambdaQuery()
                .eq(HrAttendanceClock::getUserId, userId)
                .eq(HrAttendanceClock::getWorkDate, today)
                .eq(HrAttendanceClock::getClockType, clockType)
                .eq(HrAttendanceClock::getSlotNo, slotNo)
                .last("limit 1"));
        if (exists != null) {
            throw BizException.conflict(HrAttendanceClock.IN.equals(clockType)
                    ? "该时段已经上班打卡" : "该时段已经下班打卡");
        }

        Set<String> methods = groupService.methods(group);
        NetworkMatch network = methods.contains(HrAttendanceGroup.METHOD_WIFI)
                ? matchNetwork(group, ip, request.wifiSsid(), request.wifiBssid())
                : NetworkMatch.none();
        boolean wifiMatched = network.matched();
        LocationMatch location = methods.contains(HrAttendanceGroup.METHOD_LOCATION)
                ? matchLocation(groupService.locations(group), request.latitude(), request.longitude())
                : LocationMatch.none();

        String source;
        String method;
        String status;
        if (wifiMatched) {
            source = HrAttendanceClock.SOURCE_NETWORK.equals(network.source())
                    ? HrAttendanceClock.SOURCE_NETWORK : HrAttendanceClock.SOURCE_WIFI;
            method = HrAttendanceClock.METHOD_COMPANY;
            status = workday ? punchStatus(rule, group, slotNo, clockType, now.toLocalTime())
                    : HrAttendanceClock.STATUS_NORMAL;
        } else if (location.matched()) {
            source = HrAttendanceClock.SOURCE_LOCATION;
            method = HrAttendanceClock.METHOD_COMPANY;
            status = workday ? punchStatus(rule, group, slotNo, clockType, now.toLocalTime())
                    : HrAttendanceClock.STATUS_NORMAL;
        } else {
            boolean hasLocation = methods.contains(HrAttendanceGroup.METHOD_LOCATION);
            String scope = hasLocation ? "打卡范围" : "公司 Wi-Fi";
            if (!Boolean.TRUE.equals(group.getFieldEnabled())) {
                throw BizException.badRequest("当前不在" + scope + "内，且考勤组未开启外勤打卡");
            }
            if (Boolean.TRUE.equals(group.getFieldNeedReason()) && !StringUtils.hasText(request.reason())) {
                throw BizException.badRequest(hasLocation
                        ? "当前不在打卡范围内，请填写外勤理由后再打卡"
                        : "未连接公司 Wi-Fi，请填写外勤理由后再打卡");
            }
            source = HrAttendanceClock.SOURCE_FIELD;
            method = HrAttendanceClock.METHOD_FIELD;
            status = HrAttendanceClock.STATUS_FIELD;
        }

        HrAttendanceClock clock = new HrAttendanceClock();
        clock.setUserId(userId);
        clock.setWorkDate(today);
        clock.setClockType(clockType);
        clock.setSlotNo(slotNo);
        clock.setSlotLabel(slotLabel(slotNo, rule.segmentCount(), clockType));
        clock.setClockTime(now);
        clock.setMethod(method);
        clock.setSource(source);
        clock.setSourceIp(truncate(ip, 64));
        clock.setWifiSsid(truncate(request.wifiSsid(), 100));
        clock.setWifiBssid(truncate(request.wifiBssid(), 64));
        clock.setLatitude(toDecimal(request.latitude()));
        clock.setLongitude(toDecimal(request.longitude()));
        clock.setAddress(truncate(request.address(), 255));
        clock.setDevice(truncate(request.device(), 100));
        clock.setGroupId(group.getId());
        clock.setShiftId(rule.shiftId());
        clock.setReason(truncate(request.reason(), 500));
        clock.setStatus(status);
        try {
            clockMapper.insert(clock);
        } catch (DuplicateKeyException ex) {
            throw BizException.conflict(HrAttendanceClock.IN.equals(clockType)
                    ? "该时段已经上班打卡" : "该时段已经下班打卡");
        }
        dayService.calculate(userId, today, true);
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

    /** Resolves the next expected punch for the current time. Returns null when today's punches are complete. */
    public NextPunchView nextPunch(ShiftRule rule, List<HrAttendanceClock> records, LocalTime nowTime) {
        int count = rule.segmentCount();
        if (count == 0) {
            return null;
        }
        if (rule.free()) {
            boolean hasIn = has(records, 1, HrAttendanceClock.IN);
            boolean hasOut = has(records, 1, HrAttendanceClock.OUT);
            if (!hasIn) {
                return new NextPunchView(1, HrAttendanceClock.IN, "上班打卡", null, null);
            }
            if (!hasOut) {
                return new NextPunchView(1, HrAttendanceClock.OUT, "下班打卡", null, null);
            }
            return null;
        }
        int index;
        if (nowTime.isBefore(rule.start(0))) {
            index = 0;
        } else if (nowTime.isAfter(rule.end(count - 1))) {
            index = count - 1;
        } else {
            index = -1;
            for (int i = 0; i < count; i++) {
                if (!nowTime.isBefore(rule.start(i)) && !nowTime.isAfter(rule.end(i))) {
                    index = i;
                    break;
                }
            }
            if (index < 0) {
                for (int i = 1; i < count; i++) {
                    if (nowTime.isBefore(rule.start(i))) {
                        index = i;
                        break;
                    }
                }
            }
            if (index < 0) {
                index = count - 1;
            }
        }
        // 跨段时优先补打前面已开始但未打下班卡的时段（如午休补打上午下班卡）。
        for (int i = 0; i < index; i++) {
            int slot = i + 1;
            if (has(records, slot, HrAttendanceClock.IN) && !has(records, slot, HrAttendanceClock.OUT)) {
                ShiftSegment seg = rule.segments().get(i);
                return new NextPunchView(slot, HrAttendanceClock.OUT,
                        slotLabel(slot, count, HrAttendanceClock.OUT), seg.start(), seg.end());
            }
        }
        for (int i = index; i < count; i++) {
            int slot = i + 1;
            ShiftSegment seg = rule.segments().get(i);
            if (!has(records, slot, HrAttendanceClock.IN)) {
                return new NextPunchView(slot, HrAttendanceClock.IN,
                        slotLabel(slot, count, HrAttendanceClock.IN), seg.start(), seg.end());
            }
            if (!has(records, slot, HrAttendanceClock.OUT)) {
                return new NextPunchView(slot, HrAttendanceClock.OUT,
                        slotLabel(slot, count, HrAttendanceClock.OUT), seg.start(), seg.end());
            }
        }
        return null;
    }

    private List<SegmentView> segmentViews(ShiftRule rule, HrAttendanceGroup group,
                                           List<HrAttendanceClock> records,
                                           boolean workday, LocalTime nowTime) {
        List<SegmentView> views = new ArrayList<>();
        int count = rule.segmentCount();
        int graceLate = group.getLateGraceMinutes() == null ? 0 : group.getLateGraceMinutes();
        int graceEarly = group.getEarlyGraceMinutes() == null ? 0 : group.getEarlyGraceMinutes();
        for (int i = 0; i < count; i++) {
            int slot = i + 1;
            ShiftSegment seg = rule.segments().get(i);
            HrAttendanceClock in = find(records, slot, HrAttendanceClock.IN);
            HrAttendanceClock out = find(records, slot, HrAttendanceClock.OUT);
            LocalTime segStart = rule.start(i);
            LocalTime segEnd = rule.end(i);

            String inStatus = null;
            if (in != null) {
                LocalTime latest = segStart.plusMinutes(rule.flexStartMinutes() + graceLate);
                inStatus = !rule.free() && in.getClockTime().toLocalTime().isAfter(latest)
                        ? HrAttendanceClock.STATUS_LATE : HrAttendanceClock.STATUS_NORMAL;
            }
            String outStatus = null;
            if (out != null) {
                LocalTime earliest = segEnd.minusMinutes(rule.flexEndMinutes() + graceEarly);
                outStatus = !rule.free() && out.getClockTime().toLocalTime().isBefore(earliest)
                        ? HrAttendanceClock.STATUS_EARLY : HrAttendanceClock.STATUS_NORMAL;
            }
            boolean complete = in != null && out != null;
            boolean missing = false;
            if (workday && !complete) {
                boolean inMissing = in == null
                        && nowTime.isAfter(segStart.plusMinutes(rule.flexStartMinutes() + graceLate));
                boolean outMissing = out == null && nowTime.isAfter(segEnd);
                missing = inMissing || outMissing;
            }
            views.add(new SegmentView(slot, slotLabel(slot, count, null), seg.start(), seg.end(),
                    in == null ? null : in.getClockTime(), out == null ? null : out.getClockTime(),
                    inStatus, outStatus, complete, missing));
        }
        return views;
    }

    private static String punchStatus(ShiftRule rule, HrAttendanceGroup group, int slotNo,
                                      String clockType, LocalTime time) {
        if (rule.free()) {
            return HrAttendanceClock.STATUS_NORMAL;
        }
        int idx = Math.min(Math.max(slotNo - 1, 0), rule.segmentCount() - 1);
        int graceLate = group.getLateGraceMinutes() == null ? 0 : group.getLateGraceMinutes();
        int graceEarly = group.getEarlyGraceMinutes() == null ? 0 : group.getEarlyGraceMinutes();
        if (HrAttendanceClock.IN.equals(clockType)) {
            LocalTime latest = rule.start(idx).plusMinutes(rule.flexStartMinutes() + graceLate);
            return time.isAfter(latest) ? HrAttendanceClock.STATUS_LATE : HrAttendanceClock.STATUS_NORMAL;
        }
        LocalTime earliest = rule.end(idx).minusMinutes(rule.flexEndMinutes() + graceEarly);
        return time.isBefore(earliest) ? HrAttendanceClock.STATUS_EARLY : HrAttendanceClock.STATUS_NORMAL;
    }

    private static String slotLabel(int slotNo, int count, String clockType) {
        String action = clockType == null ? "" : (HrAttendanceClock.IN.equals(clockType) ? "上班" : "下班");
        return count > 1 ? "第" + slotNo + "段" + action : action;
    }

    private static boolean has(List<HrAttendanceClock> records, int slot, String type) {
        return find(records, slot, type) != null;
    }

    private static HrAttendanceClock find(List<HrAttendanceClock> records, int slot, String type) {
        for (HrAttendanceClock record : records) {
            if (type.equals(record.getClockType()) && slotOf(record) == slot) {
                return record;
            }
        }
        return null;
    }

    private static int slotOf(HrAttendanceClock clock) {
        return clock.getSlotNo() == null || clock.getSlotNo() < 1 ? 1 : clock.getSlotNo();
    }

    private static NetworkMatch matchNetwork(HrAttendanceGroup group, String ip, String ssid, String bssid) {
        if (StringUtils.hasText(bssid) && containsBssid(group.getWifiBssids(), bssid)) {
            return new NetworkMatch(true, "公司 Wi-Fi（BSSID）", HrAttendanceClock.SOURCE_WIFI);
        }
        if (StringUtils.hasText(ssid) && containsSsid(group.getWifiSsids(), ssid)) {
            return new NetworkMatch(true, "公司 Wi-Fi（SSID）", HrAttendanceClock.SOURCE_WIFI);
        }
        if (StringUtils.hasText(ip) && StringUtils.hasText(group.getAllowedIpCidrs())) {
            for (String cidr : group.getAllowedIpCidrs().split("[,;，；\\s]+")) {
                if (!StringUtils.hasText(cidr)) {
                    continue;
                }
                try {
                    if (new IpAddressMatcher(cidr.trim()).matches(ip)) {
                        return new NetworkMatch(true, "公司网络（IP）", HrAttendanceClock.SOURCE_NETWORK);
                    }
                } catch (IllegalArgumentException ex) {
                    log.warn("ignore malformed attendance CIDR '{}' on group {}", cidr, group.getId());
                }
            }
        }
        return NetworkMatch.none();
    }

    private static LocationMatch matchLocation(List<ClockLocation> locations, Double latitude, Double longitude) {
        if (locations.isEmpty() || latitude == null || longitude == null) {
            return LocationMatch.none();
        }
        for (ClockLocation location : locations) {
            if (location.latitude() == null || location.longitude() == null) {
                continue;
            }
            int radius = location.radius() == null ? 200 : location.radius();
            if (distance(latitude, longitude, location.latitude(), location.longitude()) <= radius) {
                String label = location.name();
                if (StringUtils.hasText(location.address())) {
                    label = label + "（" + location.address() + "）";
                }
                return new LocationMatch(true, label);
            }
        }
        return LocationMatch.none();
    }

    private static double distance(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return EARTH_RADIUS_METERS * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** SSID 可能包含空格，只按逗号/分号/换行分隔，忽略大小写比较。 */
    private static boolean containsSsid(String csv, String value) {
        if (!StringUtils.hasText(csv) || !StringUtils.hasText(value)) {
            return false;
        }
        String target = value.trim();
        for (String item : csv.split("[,;，；\\n]+")) {
            if (item.trim().equalsIgnoreCase(target)) {
                return true;
            }
        }
        return false;
    }

    /** BSSID 去掉分隔符并转小写后比较，兼容 AA:BB:.. / aa-bb-.. 等写法。 */
    private static boolean containsBssid(String csv, String value) {
        if (!StringUtils.hasText(csv) || !StringUtils.hasText(value)) {
            return false;
        }
        String target = normalizeBssid(value);
        for (String item : csv.split("[,;，；\\s]+")) {
            if (normalizeBssid(item).equals(target)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeBssid(String value) {
        return value.replaceAll("[-:\\s]", "").toLowerCase(java.util.Locale.ROOT);
    }

    private ClockView toView(HrAttendanceClock clock) {
        return new ClockView(clock.getId(), clock.getWorkDate(), clock.getClockType(),
                clock.getClockTime(), clock.getMethod(), clock.getStatus(),
                clock.getReason(), clock.getWifiSsid(),
                clock.getSlotNo() == null ? 1 : clock.getSlotNo(), clock.getSlotLabel(),
                clock.getSource(), clock.getLatitude(), clock.getLongitude(),
                clock.getAddress(), clock.getDevice());
    }

    private static BigDecimal toDecimal(Double value) {
        return value == null ? null : BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP);
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private static int nz(Integer value) {
        return value == null ? 0 : value;
    }

    private record NetworkMatch(boolean matched, String label, String source) {
        static NetworkMatch none() {
            return new NetworkMatch(false, "外勤网络", null);
        }
    }

    private record LocationMatch(boolean matched, String label) {
        static LocationMatch none() {
            return new LocationMatch(false, "未在打卡地点范围内");
        }
    }
}
