package com.huagong.erp.platform.inventory.transfer.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record TransferItemRequest(
        @NotNull(message = "产品不能为空") Long productId,
        @NotNull(message = "数量不能为空")
        @DecimalMin(value = "0.0001", message = "数量必须大于 0")
        BigDecimal quantity,
        @DecimalMin(value = "0.0000", message = "单价不能为负")
        BigDecimal unitPrice,
        @Size(max = 50) String batchNo,
        java.util.List<@Size(max = 100) String> serialNos,
        @Size(max = 255) String remark
) {
}
