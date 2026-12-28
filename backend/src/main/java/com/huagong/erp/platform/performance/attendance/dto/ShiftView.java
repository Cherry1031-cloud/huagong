package com.huagong.erp.platform.performance.attendance.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalTime;
import java.util.List;

public record ShiftView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        String shiftType,
        @JsonFormat(pattern = "HH:mm") LocalTime workStart,
        @JsonFormat(pattern = "HH:mm") LocalTime workEnd,
        List<ShiftSegment> segments,
        Integer flexStartMinutes,
        Integer flexEndMinutes,
        String workDays,
        String color,
        Integer status,
        Integer sort
) {
}
