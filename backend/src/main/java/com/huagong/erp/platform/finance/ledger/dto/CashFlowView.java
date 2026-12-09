package com.huagong.erp.platform.finance.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CashFlowView(
        LocalDate from,
        LocalDate to,
        BigDecimal operatingNet,
        BigDecimal investingNet,
        BigDecimal financingNet,
        BigDecimal net,
        List<CashFlowRow> rows
) {
    public record CashFlowRow(String sourceType, String label, String category, BigDecimal amount) {
    }
}
