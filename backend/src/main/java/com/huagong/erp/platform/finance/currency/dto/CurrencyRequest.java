package com.huagong.erp.platform.finance.currency.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CurrencyRequest(
        @NotBlank(message = "币种编码不能为空") @Size(max = 10) String code,
        @NotBlank(message = "币种名称不能为空") @Size(max = 50) String name,
        @Size(max = 10) String symbol,
        @NotNull(message = "汇率不能为空")
        @DecimalMin(value = "0.000001", message = "汇率必须大于 0")
        BigDecimal rateToBase,
        Integer status,
        @Size(max = 500) String remark
) {
}
