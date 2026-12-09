package com.huagong.erp.platform.finance.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record EquityStatementView(
        LocalDate asOf,
        BigDecimal openingTotal,
        BigDecimal increaseTotal,
        BigDecimal decreaseTotal,
        BigDecimal endingTotal,
        List<EquityRow> rows
) {
    public record EquityRow(String code, String name, BigDecimal opening,
                            BigDecimal increase, BigDecimal decrease, BigDecimal ending) {
    }
}
