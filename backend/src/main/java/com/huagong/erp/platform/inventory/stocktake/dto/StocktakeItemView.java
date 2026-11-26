package com.huagong.erp.platform.inventory.stocktake.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record StocktakeItemView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        String unit,
        BigDecimal bookQty,
        BigDecimal actualQty,
        BigDecimal diffQty,
        BigDecimal unitPrice,
        String remark
) {
}
