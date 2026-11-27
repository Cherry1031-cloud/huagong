package com.huagong.erp.platform.finance.bank.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
