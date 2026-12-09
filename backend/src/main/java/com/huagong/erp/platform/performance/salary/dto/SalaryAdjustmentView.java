package com.huagong.erp.platform.performance.salary.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record SalaryAdjustmentView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long userId,
        BigDecimal beforeBase,
        BigDecimal afterBase,
        BigDecimal beforeSocial,
        BigDecimal afterSocial,
        BigDecimal beforeFund,
        BigDecimal afterFund,
        LocalDate effectiveDate,
        String reason,
        @JsonSerialize(using = ToStringSerializer.class) Long operatorId,
        String operatorName,
        LocalDateTime createdAt
) {
}
