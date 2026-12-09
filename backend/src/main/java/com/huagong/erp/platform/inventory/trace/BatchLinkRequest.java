package com.huagong.erp.platform.inventory.trace;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record BatchLinkRequest(
        @NotNull(message = "源产品不能为空") Long sourceProductId,
        @NotBlank(message = "源批号不能为空") @Size(max = 50) String sourceBatchNo,
        @NotNull(message = "成品产品不能为空") Long targetProductId,
        @NotBlank(message = "成品批号不能为空") @Size(max = 50) String targetBatchNo,
        @NotNull(message = "数量不能为空")
        @DecimalMin(value = "0.0001", message = "数量必须大于 0") BigDecimal quantity,
        @Size(max = 255) String remark
) {
}
