package com.huagong.erp.platform.performance.commission.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CommissionRuleRequest(
        @NotBlank(message = "规则名称不能为空") @Size(max = 100) String name,
        @NotNull(message = "毛利下限不能为空")
        @DecimalMin(value = "0.0000", message = "毛利下限不能为负")
        BigDecimal minProfit,
        @DecimalMin(value = "0.0000", message = "毛利上限不能为负")
        BigDecimal maxProfit,
        @NotNull(message = "提成比例不能为空")
        @DecimalMin(value = "0.0000", message = "提成比例不能为负")
        @DecimalMax(value = "1.0000", message = "提成比例不能超过 100%")
        BigDecimal rate,
        Integer status,
        @Size(max = 500) String remark
) {
}
