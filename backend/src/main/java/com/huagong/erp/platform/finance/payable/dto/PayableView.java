package com.huagong.erp.platform.finance.payable.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PayableView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long purchaseOrderId,
        String orderCode,
        String sourceType,
        @JsonSerialize(using = ToStringSerializer.class) Long supplierId,
        String supplierName,
        BigDecimal totalAmount,
        String currency,
        BigDecimal exchangeRate,
        BigDecimal baseTotalAmount,
        BigDecimal basePaidAmount,
        BigDecimal paidAmount,
        BigDecimal outstandingAmount,
        LocalDate dueDate,
        String status,
        String remark,
        LocalDateTime createdAt
) {
}
