package com.huagong.erp.platform.finance.statement.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SupplierStatementView(
        @JsonSerialize(using = ToStringSerializer.class) Long supplierId,
        String supplierName,
        LocalDate from,
        LocalDate to,
        BigDecimal totalAmount,
        BigDecimal totalPaid,
        BigDecimal totalOutstanding,
        List<StatementLine> lines
) {
}
