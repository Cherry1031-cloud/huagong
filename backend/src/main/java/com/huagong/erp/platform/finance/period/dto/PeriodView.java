package com.huagong.erp.platform.finance.period.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record PeriodView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String period,
        String status,
        LocalDateTime closedAt,
        String closedByName,
        String remark,
        LocalDateTime updatedAt
) {
}
