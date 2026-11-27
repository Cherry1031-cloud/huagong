package com.huagong.erp.platform.performance.attendance.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;

public record HolidayView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        LocalDate holidayDate,
        String name,
        String type
) {
}
