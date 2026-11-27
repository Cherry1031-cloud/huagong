package com.huagong.erp.platform.finance.invoice.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record InvoiceView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String direction,
        String invoiceType,
        String currency,
        BigDecimal exchangeRate,
        String invoiceCode,
        String invoiceNo,
        @JsonSerialize(using = ToStringSerializer.class) Long partnerId,
        String partnerName,
        LocalDate invoiceDate,
        BigDecimal amountExclTax,
        BigDecimal taxRate,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        BigDecimal baseAmountExclTax,
        BigDecimal baseTaxAmount,
        BigDecimal baseTotalAmount,
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String contractCode,
        @JsonSerialize(using = ToStringSerializer.class) Long purchaseOrderId,
        String purchaseOrderCode,
        String status,
        String remark,
        LocalDateTime createdAt
) {
}
