package com.huagong.erp.platform.performance.attendance.service;

import com.huagong.erp.platform.performance.attendance.dto.ShiftSegment;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

/** Effective attendance rule resolved from a shift or the legacy attendance setting. */
public record ShiftRule(
        Long shiftId,
        String shiftType,
        List<ShiftSegment> segments,
        int flexStartMinutes,
        int flexEndMinutes,
        Set<Integer> workDays
) {

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    public int segmentCount() {
        return segments.size();
    }

    public LocalTime start(int index) {
        return LocalTime.parse(segments.get(index).start(), HHMM);
    }

    public LocalTime end(int index) {
        return LocalTime.parse(segments.get(index).end(), HHMM);
    }

    public LocalTime firstStart() {
        return start(0);
    }

    public LocalTime lastEnd() {
        return end(segments.size() - 1);
    }

    public boolean free() {
        return "FREE".equals(shiftType);
    }

    public boolean isWorkday(java.time.DayOfWeek dayOfWeek) {
        return workDays.contains(dayOfWeek.getValue());
    }
}
