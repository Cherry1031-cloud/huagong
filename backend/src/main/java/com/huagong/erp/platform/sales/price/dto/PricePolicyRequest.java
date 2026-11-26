package com.huagong.erp.platform.sales.price.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PricePolicyRequest(
        @NotBlank(message = "策略名称不能为空") @Size(max = 100) String name,
        Long customerId,
        Long productId,
        @NotNull(message = "折扣率不能为空")
        @DecimalMin(value = "0.0000", message = "折扣率不能为负")
        @DecimalMax(value = "1.0000", message = "折扣率不能超过 100%")
        BigDecimal discountRate,
        @DecimalMin(value = "0.0000", message = "最小数量不能为负")
        BigDecimal minQuantity,
        Integer priority,
        LocalDate startDate,
        LocalDate endDate,
        Integer status,
        @Size(max = 500) String remark
) {
}
