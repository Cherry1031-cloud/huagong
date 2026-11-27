package com.huagong.erp.platform.finance.opening.dto;

import java.math.BigDecimal;
import java.util.List;

public record OpeningBalanceView(
        Integer year,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        List<OpeningBalanceRow> rows
) {
}
