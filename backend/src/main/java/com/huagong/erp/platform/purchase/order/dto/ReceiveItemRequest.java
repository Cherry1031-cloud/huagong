package com.huagong.erp.platform.purchase.order.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ReceiveItemRequest(
        @NotNull(message = "订单明细不能为空") Long orderItemId,
        @NotNull(message = "入库数量不能为空")
        @DecimalMin(value = "0.0001", message = "入库数量必须大于 0")
        BigDecimal quantity
) {
}
