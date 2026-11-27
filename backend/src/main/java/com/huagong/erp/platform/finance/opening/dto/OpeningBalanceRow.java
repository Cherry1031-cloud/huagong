package com.huagong.erp.platform.finance.opening.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record OpeningBalanceRow(
        @JsonSerialize(using = ToStringSerializer.class) Long accountId,
        String code,
        String name,
        String category,
        String direction,
        BigDecimal debit,
        BigDecimal credit
) {
}
