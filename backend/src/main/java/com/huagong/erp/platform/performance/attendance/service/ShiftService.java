package com.huagong.erp.platform.performance.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.attendance.dto.ShiftRequest;
import com.huagong.erp.platform.performance.attendance.dto.ShiftSegment;
import com.huagong.erp.platform.performance.attendance.dto.ShiftView;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceSetting;
import com.huagong.erp.platform.performance.attendance.entity.HrShift;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceGroupMapper;
import com.huagong.erp.platform.performance.attendance.mapper.HrShiftMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShiftService {

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");
    private static final String DEFAULT_WORK_DAYS = "1,2,3,4,5";

    private final HrShiftMapper shiftMapper;
    private final HrAttendanceGroupMapper groupMapper;
    private final AttendanceSettingService settingService;
    private final ObjectMapper objectMapper;

    public List<ShiftView> list() {
        return shiftMapper.selectList(Wrappers.<HrShift>lambdaQuery()
                        .orderByAsc(HrShift::getSort).orderByAsc(HrShift::getId))
                .stream().map(this::toView).toList();
    }

    public ShiftView getView(Long id) {
        return toView(get(id));
    }

    public HrShift get(Long id) {
        if (id == null) {
            return null;
        }
        return shiftMapper.selectById(id);
    }

    public HrShift require(Long id) {
        HrShift shift = id == null ? null : shiftMapper.selectById(id);
        if (shift == null) {
            throw BizException.notFound("班次不存在");
        }
        return shift;
    }

    @Transactional
    public ShiftView create(ShiftRequest request) {
        ensureNameUnique(request.name().trim(), null);
        HrShift shift = new HrShift();
        apply(shift, request);
        shiftMapper.insert(shift);
        return toView(shift);
    }

    @Transactional
    public ShiftView update(Long id, ShiftRequest request) {
        HrShift shift = require(id);
        ensureNameUnique(request.name().trim(), id);
        apply(shift, request);
        shiftMapper.updateById(shift);
        return toView(shift);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        Long used = groupMapper.selectCount(Wrappers.<HrAttendanceGroup>lambdaQuery()
                .eq(HrAttendanceGroup::getShiftId, id));
        if (used != null && used > 0) {
            throw BizException.conflict("该班次已被考勤组使用，请先调整考勤组");
        }
        shiftMapper.deleteById(id);
    }

    /**
     * Parsed segments of a shift. Empty segments falls back to a single
     * work_start/work_end segment. FLEX keeps the same segments and only adds
     * flex minutes; FREE returns a single virtual segment for display.
     */
    public List<ShiftSegment> segments(HrShift shift) {
        if (shift == null) {
            return List.of();
        }
        List<ShiftSegment> parsed = parseSegments(shift.getSegments());
        if (!parsed.isEmpty()) {
            return parsed;
        }
        if (shift.getWorkStart() == null || shift.getWorkEnd() == null) {
            return List.of();
        }
        return List.of(new ShiftSegment(shift.getWorkStart().format(HHMM), shift.getWorkEnd().format(HHMM)));
    }

    public List<ShiftSegment> parseSegments(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            ShiftSegment[] arr = objectMapper.readValue(json, ShiftSegment[].class);
            if (arr == null) {
                return List.of();
            }
            List<ShiftSegment> list = new ArrayList<>(List.of(arr));
            list.sort(Comparator.comparing(seg -> LocalTime.parse(seg.start(), HHMM)));
            return list;
        } catch (Exception ex) {
            return List.of();
        }
    }

    public Set<Integer> workDays(HrShift shift) {
        String raw = shift == null ? null : shift.getWorkDays();
        if (!StringUtils.hasText(raw)) {
            raw = DEFAULT_WORK_DAYS;
        }
        Set<Integer> days = new LinkedHashSet<>();
        for (String item : raw.split("[,;\\s]+")) {
            if (!StringUtils.hasText(item)) {
                continue;
            }
            try {
                int day = Integer.parseInt(item.trim());
                if (day >= 1 && day <= 7) {
                    days.add(day);
                }
            } catch (NumberFormatException ignored) {
                // ignore malformed entry
            }
        }
        return days.isEmpty() ? Set.of(1, 2, 3, 4, 5) : days;
    }

    /** Legacy fallback shift built from hr_attendance_setting when no shift is configured. */
    public ShiftView legacyView(HrAttendanceSetting setting) {
        LocalTime start = setting == null || setting.getWorkStart() == null
                ? LocalTime.of(9, 0) : setting.getWorkStart();
        LocalTime end = setting == null || setting.getWorkEnd() == null
                ? LocalTime.of(18, 0) : setting.getWorkEnd();
        int flex = setting == null || setting.getFlexMinutes() == null ? 0 : setting.getFlexMinutes();
        return new ShiftView(null, "默认班次", HrShift.TYPE_FLEX, start, end, null,
                flex, 0, DEFAULT_WORK_DAYS, "#1677ff", 1, 0);
    }

    public HrShift firstActive() {
        return shiftMapper.selectOne(Wrappers.<HrShift>lambdaQuery()
                .eq(HrShift::getStatus, 1)
                .orderByAsc(HrShift::getSort).orderByAsc(HrShift::getId)
                .last("limit 1"));
    }

    /** Resolves the effective rule for a group's shift, falling back to the first active shift or legacy setting. */
    public ShiftRule rule(Long shiftId) {
        HrShift shift = shiftId == null ? firstActive() : get(shiftId);
        if (shift == null) {
            shift = firstActive();
        }
        if (shift != null) {
            return new ShiftRule(shift.getId(),
                    StringUtils.hasText(shift.getShiftType()) ? shift.getShiftType() : HrShift.TYPE_FIXED,
                    segments(shift),
                    shift.getFlexStartMinutes() == null ? 0 : shift.getFlexStartMinutes(),
                    shift.getFlexEndMinutes() == null ? 0 : shift.getFlexEndMinutes(),
                    workDays(shift));
        }
        HrAttendanceSetting setting = settingService.getOrCreate();
        LocalTime start = setting.getWorkStart() == null ? LocalTime.of(9, 0) : setting.getWorkStart();
        LocalTime end = setting.getWorkEnd() == null ? LocalTime.of(18, 0) : setting.getWorkEnd();
        return new ShiftRule(null, HrShift.TYPE_FLEX,
                List.of(new ShiftSegment(start.format(HHMM), end.format(HHMM))),
                setting.getFlexMinutes() == null ? 0 : setting.getFlexMinutes(),
                0, Set.of(1, 2, 3, 4, 5));
    }

    private void apply(HrShift shift, ShiftRequest request) {
        String type = StringUtils.hasText(request.shiftType()) ? request.shiftType() : HrShift.TYPE_FIXED;
        if (!Set.of(HrShift.TYPE_FIXED, HrShift.TYPE_FLEX, HrShift.TYPE_FREE).contains(type)) {
            throw BizException.badRequest("班次类型不合法");
        }
        List<ShiftSegment> segments = normalizeSegments(request.segments());
        LocalTime start = request.workStart();
        LocalTime end = request.workEnd();
        if (!segments.isEmpty()) {
            start = LocalTime.parse(segments.get(0).start(), HHMM);
            end = LocalTime.parse(segments.get(segments.size() - 1).end(), HHMM);
        }
        if (!start.isBefore(end)) {
            throw BizException.badRequest("上班时间必须早于下班时间");
        }
        if (!segments.isEmpty()) {
            for (ShiftSegment seg : segments) {
                LocalTime segStart = LocalTime.parse(seg.start(), HHMM);
                LocalTime segEnd = LocalTime.parse(seg.end(), HHMM);
                if (!segStart.isBefore(segEnd)) {
                    throw BizException.badRequest("每个时间段的开始时间必须早于结束时间");
                }
            }
        }
        shift.setName(request.name().trim());
        shift.setShiftType(type);
        shift.setWorkStart(start);
        shift.setWorkEnd(end);
        shift.setSegments(segments.isEmpty() ? null : writeSegments(segments));
        shift.setFlexStartMinutes(request.flexStartMinutes() == null ? 0 : request.flexStartMinutes());
        shift.setFlexEndMinutes(request.flexEndMinutes() == null ? 0 : request.flexEndMinutes());
        shift.setWorkDays(normalizeWorkDays(request.workDays()));
        shift.setColor(StringUtils.hasText(request.color()) ? request.color().trim() : "#1677ff");
        shift.setStatus(request.status() == null ? 1 : request.status());
        shift.setSort(request.sort() == null ? 0 : request.sort());
    }

    private List<ShiftSegment> normalizeSegments(List<ShiftSegment> input) {
        if (input == null || input.isEmpty()) {
            return List.of();
        }
        List<ShiftSegment> cleaned = input.stream()
                .filter(seg -> seg != null && StringUtils.hasText(seg.start()) && StringUtils.hasText(seg.end()))
                .map(seg -> new ShiftSegment(seg.start().trim(), seg.end().trim()))
                .sorted(Comparator.comparing(seg -> LocalTime.parse(seg.start(), HHMM)))
                .collect(Collectors.toList());
        for (int i = 1; i < cleaned.size(); i++) {
            LocalTime prevEnd = LocalTime.parse(cleaned.get(i - 1).end(), HHMM);
            LocalTime nextStart = LocalTime.parse(cleaned.get(i).start(), HHMM);
            if (nextStart.isBefore(prevEnd)) {
                throw BizException.badRequest("多段卡时间段不能重叠");
            }
        }
        if (cleaned.size() > 3) {
            throw BizException.badRequest("最多支持 3 个打卡时间段");
        }
        return cleaned;
    }

    private String writeSegments(List<ShiftSegment> segments) {
        try {
            return objectMapper.writeValueAsString(segments);
        } catch (Exception ex) {
            throw BizException.badRequest("班次时间段格式不正确");
        }
    }

    private static String normalizeWorkDays(String raw) {
        if (!StringUtils.hasText(raw)) {
            return DEFAULT_WORK_DAYS;
        }
        Set<Integer> days = new LinkedHashSet<>();
        for (String item : raw.split("[,;\\s]+")) {
            if (!StringUtils.hasText(item)) {
                continue;
            }
            try {
                int day = Integer.parseInt(item.trim());
                if (day >= 1 && day <= 7) {
                    days.add(day);
                }
            } catch (NumberFormatException ignored) {
                // ignore
            }
        }
        if (days.isEmpty()) {
            throw BizException.badRequest("工作日配置不合法");
        }
        return days.stream().sorted().map(String::valueOf).collect(Collectors.joining(","));
    }

    private void ensureNameUnique(String name, Long excludeId) {
        Long count = shiftMapper.selectCount(Wrappers.<HrShift>lambdaQuery()
                .eq(HrShift::getName, name)
                .ne(excludeId != null, HrShift::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("班次名称已存在");
        }
    }

    private ShiftView toView(HrShift shift) {
        return new ShiftView(shift.getId(), shift.getName(), shift.getShiftType(),
                shift.getWorkStart(), shift.getWorkEnd(), segments(shift),
                shift.getFlexStartMinutes(), shift.getFlexEndMinutes(), shift.getWorkDays(),
                shift.getColor(), shift.getStatus(), shift.getSort());
    }
}
