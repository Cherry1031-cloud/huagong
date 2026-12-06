package com.huagong.erp.sales.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record LineItemRequest(
        Integer lineNo,
        Long productId,
        Long contractItemId,
        @NotBlank(message = "商品名称不能为空") @Size(max = 200) String productName,
        @Size(max = 100) String spec,
        @Size(max = 20) String unit,
        @NotNull(message = "数量不能为空") BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal taxRate,
        BigDecimal discountRate,
        BigDecimal costPrice,
        @Size(max = 255) String remark
) {
}
