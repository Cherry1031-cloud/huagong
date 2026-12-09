package com.huagong.erp.platform.inventory.location.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record LocationMoveRequest(
        @NotNull(message = "产品不能为空") Long productId,
        @NotNull(message = "仓库不能为空") Long warehouseId,
        Long fromLocationId,
        Long toLocationId,
        @NotNull(message = "数量不能为空")
        @DecimalMin(value = "0.0001", message = "数量必须大于 0")
        BigDecimal quantity,
        @Size(max = 255) String remark
) {
}
