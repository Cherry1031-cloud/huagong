package com.huagong.erp.platform.purchase.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record ReceiveRequest(
        @NotNull(message = "入库仓库不能为空") Long warehouseId,
        @Valid List<ReceiveItemRequest> items
) {
}
