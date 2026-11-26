package com.huagong.erp.platform.finance.statement.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record StatementLine(
        String code,
        String title,
        LocalDate date,
        BigDecimal amount,
        BigDecimal received,
        BigDecimal outstanding,
        String status
) {
}
