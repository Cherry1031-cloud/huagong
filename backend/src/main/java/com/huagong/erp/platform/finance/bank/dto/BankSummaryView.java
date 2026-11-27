package com.huagong.erp.platform.finance.bank.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record BankSummaryView(
        @JsonSerialize(using = ToStringSerializer.class) Long bankAccountId,
        String accountNo,
        BigDecimal bookBalance,
        BigDecimal statementBalance,
        BigDecimal difference,
        long unmatchedCount
) {
}
