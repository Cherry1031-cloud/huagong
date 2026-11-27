package com.huagong.erp.platform.performance.leave.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record LeaveTypeView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        BigDecimal annualQuotaDays,
        BigDecimal usedDays,
        BigDecimal remainingDays
) {
}
