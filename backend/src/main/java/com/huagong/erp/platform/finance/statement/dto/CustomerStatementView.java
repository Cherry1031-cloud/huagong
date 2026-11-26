package com.huagong.erp.platform.finance.statement.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CustomerStatementView(
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String customerName,
        LocalDate from,
        LocalDate to,
        BigDecimal totalAmount,
        BigDecimal totalReceived,
        BigDecimal totalOutstanding,
        List<StatementLine> lines
) {
}
