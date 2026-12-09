package com.huagong.erp.platform.finance.ledger.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 应收账款明细账与总账（1122）余额对账。
 */
public record ArReconciliationView(
        LocalDate asOf,
        BigDecimal glBalance,
        BigDecimal subledgerBalance,
        BigDecimal difference,
        boolean matched,
        List<ArReconciliationRow> rows
) {
    public record ArReconciliationRow(
            @JsonSerialize(using = ToStringSerializer.class) Long customerId,
            String customerName,
            BigDecimal subledgerOutstanding
    ) {
    }
}
