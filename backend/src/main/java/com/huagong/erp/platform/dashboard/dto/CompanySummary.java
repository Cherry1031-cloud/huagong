package com.huagong.erp.platform.dashboard.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record CompanySummary(
        @JsonSerialize(using = ToStringSerializer.class) Long companyId,
        String code,
        String name,
        long customerCount,
        BigDecimal contractAmount,
        BigDecimal receivableAmount
) {
}
