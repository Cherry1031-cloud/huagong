package com.huagong.erp.platform.finance.payable.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PaymentRequest(
        @NotNull(message = "付款金额不能为空")
        @DecimalMin(value = "0.0001", message = "付款金额必须大于 0")
        BigDecimal amount,
        LocalDate payDate,
        @jakarta.validation.constraints.DecimalMin(value = "0.0001", message = "汇率必须大于 0")
        BigDecimal exchangeRate,
        @Size(max = 20) String method,
        @Size(max = 500) String remark
) {
}
