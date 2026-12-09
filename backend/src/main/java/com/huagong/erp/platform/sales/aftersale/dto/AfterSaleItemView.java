package com.huagong.erp.platform.sales.aftersale.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record AfterSaleItemView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        BigDecimal quantity,
        @JsonSerialize(using = ToStringSerializer.class) Long warehouseId,
        @JsonSerialize(using = ToStringSerializer.class) Long locationId,
        String batchNo,
        @JsonSerialize(using = ToStringSerializer.class) Long replacementProductId,
        BigDecimal replacementQuantity,
        @JsonSerialize(using = ToStringSerializer.class) Long stockInId,
        @JsonSerialize(using = ToStringSerializer.class) Long stockOutId,
        String stockInCode,
        String stockOutCode
) {
}
