package com.huagong.erp.platform.sales.aftersale.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AfterSaleItemRequest(
        @NotNull Long productId,
        @NotNull @DecimalMin("0.0001") BigDecimal quantity,
        @NotNull Long warehouseId,
        Long locationId,
        @Size(max = 50) String batchNo,
        Long replacementProductId,
        @DecimalMin("0.0000") BigDecimal replacementQuantity
) {
}
