package com.huagong.erp.platform.sales.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ReceiveRequest(
        @NotNull(message = "收款金额不能为空")
        @DecimalMin(value = "0.0001", message = "收款金额必须大于 0")
        BigDecimal amount,
        @Size(max = 500) String remark
) {
}
