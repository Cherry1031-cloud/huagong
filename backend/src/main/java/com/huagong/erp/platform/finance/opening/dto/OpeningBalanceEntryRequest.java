package com.huagong.erp.platform.finance.opening.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record OpeningBalanceEntryRequest(
        @NotNull(message = "科目不能为空") Long accountId,
        BigDecimal debit,
        BigDecimal credit
) {
}
