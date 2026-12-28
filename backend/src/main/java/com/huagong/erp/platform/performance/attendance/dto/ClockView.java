package com.huagong.erp.platform.performance.attendance.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ClockView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        LocalDate workDate,
        String clockType,
        LocalDateTime clockTime,
        String method,
        String status,
        String reason,
        String wifiSsid,
        Integer slotNo,
        String slotLabel,
        String source,
        BigDecimal latitude,
        BigDecimal longitude,
        String address,
        String device
) {
}
