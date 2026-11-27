package com.huagong.erp.platform.finance.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record IncomeStatementView(
        LocalDate from,
        LocalDate to,
        BigDecimal revenue,
        BigDecimal expense,
        BigDecimal profit,
        List<FinancialReportRow> rows
) {
}
