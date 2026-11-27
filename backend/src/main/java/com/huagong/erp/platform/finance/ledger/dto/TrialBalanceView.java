package com.huagong.erp.platform.finance.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record TrialBalanceView(
        LocalDate from,
        LocalDate to,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        List<TrialBalanceRow> rows
) {
}
