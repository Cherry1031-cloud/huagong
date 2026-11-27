package com.huagong.erp.platform.finance.ledger.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record VoucherEntryView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        Integer lineNo,
        @JsonSerialize(using = ToStringSerializer.class) Long accountId,
        String accountCode,
        String accountName,
        String summary,
        BigDecimal debit,
        BigDecimal credit
) {
}
