package com.huagong.erp.platform.performance.attendance.dto;

import jakarta.validation.constraints.Pattern;

public record ShiftSegment(
        @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "时间段格式应为 HH:mm") String start,
        @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "时间段格式应为 HH:mm") String end
) {
}
