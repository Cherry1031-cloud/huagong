package com.huagong.erp.platform.purchase.order.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record OrderView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long supplierId,
        String supplierName,
        LocalDate orderDate,
        LocalDate expectedDate,
        String status,
        BigDecimal totalQuantity,
        BigDecimal totalAmount,
        @JsonSerialize(using = ToStringSerializer.class) Long stockInId,
        String stockInCode,
        String remark,
        String employeeName,
        String employeeNo,
        LocalDateTime createdAt,
        List<OrderItemView> items
) {
}
