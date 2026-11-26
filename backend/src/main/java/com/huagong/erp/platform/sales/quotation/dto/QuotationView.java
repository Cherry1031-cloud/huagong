package com.huagong.erp.platform.sales.quotation.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record QuotationView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String customerName,
        String title,
        String status,
        LocalDate validUntil,
        @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
        String ownerName,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        String deptName,
        String currency,
        BigDecimal taxRate,
        BigDecimal amountExclTax,
        BigDecimal taxAmount,
        BigDecimal amountInclTax,
        BigDecimal discountAmount,
        BigDecimal freightAmount,
        BigDecimal totalAmount,
        BigDecimal costAmount,
        BigDecimal grossProfit,
        String paymentTerms,
        String deliveryAddress,
        String remark,
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String contractCode,
        LocalDateTime convertedAt,
        LocalDateTime createdAt,
        List<QuotationItemView> items
) {
}
