package com.huagong.erp.platform.finance.ledger.dto;

import java.math.BigDecimal;

public record FinancialReportRow(
        String code,
        String name,
        String category,
        BigDecimal amount
) {
}
