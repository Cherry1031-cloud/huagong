package com.huagong.erp.platform.performance.commission.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record CommissionView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String contractCode,
        String contractTitle,
        @JsonSerialize(using = ToStringSerializer.class) Long userId,
        String username,
        String realName,
        BigDecimal grossProfit,
        BigDecimal rate,
        BigDecimal amount,
        BigDecimal originalAmount,
        BigDecimal reversedAmount,
        String period,
        String status,
        String remark
) {
}
