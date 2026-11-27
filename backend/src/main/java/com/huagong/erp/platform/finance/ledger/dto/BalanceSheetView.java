package com.huagong.erp.platform.finance.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record BalanceSheetView(
        LocalDate asOf,
        BigDecimal totalAssets,
        BigDecimal totalLiabilities,
        BigDecimal totalEquity,
        List<FinancialReportRow> rows
) {
}
