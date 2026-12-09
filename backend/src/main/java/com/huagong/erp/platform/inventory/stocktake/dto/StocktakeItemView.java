package com.huagong.erp.platform.inventory.stocktake.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record StocktakeItemView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        String unit,
        BigDecimal bookQty,
        BigDecimal actualQty,
        BigDecimal diffQty,
        String serialNos,
        BigDecimal unitPrice,
        String remark
) {
}
