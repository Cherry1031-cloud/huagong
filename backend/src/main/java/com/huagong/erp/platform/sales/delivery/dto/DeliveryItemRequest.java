package com.huagong.erp.platform.sales.delivery.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record DeliveryItemRequest(
        @NotNull(message = "合同明细不能为空") Long contractItemId,
        @NotNull(message = "数量不能为空")
        @DecimalMin(value = "0.0001", message = "数量必须大于 0")
        BigDecimal quantity,
        @Size(max = 255) String remark
) {
}
