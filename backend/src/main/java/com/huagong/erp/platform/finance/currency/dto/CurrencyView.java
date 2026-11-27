package com.huagong.erp.platform.finance.currency.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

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
