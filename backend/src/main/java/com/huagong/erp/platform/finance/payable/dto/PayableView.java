package com.huagong.erp.platform.finance.payable.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PayableView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long purchaseOrderId,
        String orderCode,
        @JsonSerialize(using = ToStringSerializer.class) Long supplierId,
        String supplierName,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal outstandingAmount,
        LocalDate dueDate,
        String status,
        String remark,
        LocalDateTime createdAt
) {
}
