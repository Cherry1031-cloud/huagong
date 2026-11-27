package com.huagong.erp.platform.finance.currency.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CurrencyView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        String symbol,
        BigDecimal rateToBase,
        Integer status,
        String remark,
        LocalDateTime createdAt
) {
}
