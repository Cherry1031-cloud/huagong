package com.huagong.erp.platform.finance.ledger.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record VoucherEntryRequest(
        @NotNull(message = "科目不能为空") Long accountId,
        @Size(max = 255) String summary,
        BigDecimal debit,
        BigDecimal credit
) {
}
