package com.huagong.erp.platform.purchase.preturn.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ReturnView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long supplierId,
        String supplierName,
        @JsonSerialize(using = ToStringSerializer.class) Long purchaseOrderId,
        String purchaseOrderCode,
        @JsonSerialize(using = ToStringSerializer.class) Long warehouseId,
        String warehouseName,
        LocalDate returnDate,
        String status,
        BigDecimal totalQuantity,
        BigDecimal totalAmount,
        String remark,
        LocalDateTime createdAt,
        List<ReturnItemView> items
) {
}
