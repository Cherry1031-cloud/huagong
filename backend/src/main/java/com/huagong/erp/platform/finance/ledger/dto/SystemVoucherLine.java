package com.huagong.erp.platform.finance.ledger.dto;

import java.math.BigDecimal;

public record SystemVoucherLine(
        String accountCode,
        String summary,
        BigDecimal debit,
        BigDecimal credit
) {
}
