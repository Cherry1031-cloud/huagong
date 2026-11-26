package com.huagong.erp.platform.sales.sreturn.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record ReturnableItemView(
        @JsonSerialize(using = ToStringSerializer.class) Long contractItemId,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        String spec,
        String unit,
        BigDecimal quantity,
        BigDecimal returnedQuantity,
        BigDecimal returnableQuantity,
        BigDecimal unitPrice,
        BigDecimal costPrice,
        String remark
) {
}
