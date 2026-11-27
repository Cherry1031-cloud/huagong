package com.huagong.erp.platform.finance.ledger.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record TrialBalanceRow(
        @JsonSerialize(using = ToStringSerializer.class) Long accountId,
        String code,
        String name,
        String category,
        String direction,
        BigDecimal debitTotal,
        BigDecimal creditTotal,
        BigDecimal balance
) {
}
