package com.huagong.erp.platform.sales.delivery.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record DeliveryItemView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long contractItemId,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        String unit,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal amount,
        BigDecimal unitCost,
        BigDecimal costAmount,
        String remark
) {
}
