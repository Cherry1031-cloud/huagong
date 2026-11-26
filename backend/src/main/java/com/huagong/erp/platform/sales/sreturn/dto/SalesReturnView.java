package com.huagong.erp.platform.sales.sreturn.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record SalesReturnView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String customerName,
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String contractCode,
        @JsonSerialize(using = ToStringSerializer.class) Long warehouseId,
        String warehouseName,
        LocalDate returnDate,
        String status,
        BigDecimal totalQuantity,
        BigDecimal totalAmount,
        String reason,
        String remark,
        LocalDateTime createdAt,
        List<SalesReturnItemView> items
) {
}
