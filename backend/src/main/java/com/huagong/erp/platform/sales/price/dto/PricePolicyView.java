package com.huagong.erp.platform.sales.price.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PricePolicyView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String customerName,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        BigDecimal discountRate,
        BigDecimal minQuantity,
        Integer priority,
        LocalDate startDate,
        LocalDate endDate,
        Integer status,
        String remark,
        LocalDateTime createdAt
) {
}
