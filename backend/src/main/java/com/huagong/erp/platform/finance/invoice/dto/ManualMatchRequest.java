package com.huagong.erp.platform.finance.invoice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ManualMatchRequest(
        @NotNull(message = "收款记录不能为空") Long receiptId,
        @NotNull(message = "核销金额不能为空")
        @DecimalMin(value = "0.0001", message = "核销金额必须大于 0") BigDecimal amount
) {
}
