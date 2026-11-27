package com.huagong.erp.platform.finance.einvoice.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EinvoiceView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long invoiceId,
        String invoiceNo,
        String einvoiceNo,
        String buyerName,
        String buyerTaxNo,
        String sellerName,
        String sellerTaxNo,
        String currency,
        BigDecimal amountExclTax,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        BigDecimal baseTotalAmount,
        String status,
        LocalDateTime issuedAt,
        String remark,
        LocalDateTime createdAt
) {
}
