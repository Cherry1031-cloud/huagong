package com.huagong.erp.platform.sales.contract.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ContractItemRequest(
        Long productId,
        @NotBlank(message = "产品名称不能为空") @Size(max = 200) String productName,
        @Size(max = 100) String spec,
        @Size(max = 20) String unit,
        @NotNull(message = "数量不能为空")
        @DecimalMin(value = "0.0000", message = "数量不能为负")
        BigDecimal quantity,
        @NotNull(message = "单价不能为空")
        @DecimalMin(value = "0.0000", message = "单价不能为负")
        BigDecimal unitPrice,
        @DecimalMin(value = "0.0000", message = "税率不能为负")
        @DecimalMax(value = "1.0000", message = "税率不能超过 100%")
        BigDecimal taxRate,
        @DecimalMin(value = "0.0000", message = "折扣率不能为负")
        @DecimalMax(value = "1.0000", message = "折扣率不能超过 100%")
        BigDecimal discountRate,
        @DecimalMin(value = "0.0000", message = "成本价不能为负")
        BigDecimal costPrice,
        LocalDate deliveryDate,
        @Size(max = 255) String remark
) {
}
