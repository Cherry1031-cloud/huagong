package com.huagong.erp.platform.inventory.stocktake.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record StocktakeItemRequest(
        @NotNull(message = "产品不能为空") Long productId,
        @NotNull(message = "实盘数量不能为空")
        @DecimalMin(value = "0.0000", message = "实盘数量不能为负")
        BigDecimal actualQty,
        java.util.List<@Size(max = 100) String> serialNos,
        @Size(max = 255) String remark
) {
}
