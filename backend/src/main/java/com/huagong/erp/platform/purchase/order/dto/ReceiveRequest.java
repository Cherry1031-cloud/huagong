package com.huagong.erp.platform.purchase.order.dto;

import jakarta.validation.constraints.NotNull;

public record ReceiveRequest(
        @NotNull(message = "入库仓库不能为空") Long warehouseId
) {
}
