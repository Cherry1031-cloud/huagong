package com.huagong.erp.platform.finance.invoice.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record InvoiceMatchView(
        @JsonSerialize(using = ToStringSerializer.class) Long invoiceId,
        String invoiceNo,
        BigDecimal invoiceAmount,
        BigDecimal matchedAmount,
        BigDecimal remainingAmount,
        List<Allocation> allocations
) {
    public record Allocation(
            @JsonSerialize(using = ToStringSerializer.class) Long receiptId,
            LocalDate receiveDate,
            BigDecimal baseAmount
    ) {
    }
}
