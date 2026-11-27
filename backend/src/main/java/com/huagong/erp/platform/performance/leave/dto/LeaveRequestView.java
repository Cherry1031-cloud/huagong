package com.huagong.erp.platform.performance.leave.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record LeaveRequestView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long userId,
        String username,
        String realName,
        @JsonSerialize(using = ToStringSerializer.class) Long typeId,
        String typeName,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal days,
        String halfDay,
        String reason,
        String status,
        LocalDateTime createdAt
) {
}
