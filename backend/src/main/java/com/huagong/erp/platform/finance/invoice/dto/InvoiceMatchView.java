package com.huagong.erp.platform.finance.invoice.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
