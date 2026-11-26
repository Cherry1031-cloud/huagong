package com.huagong.erp.platform.finance.expense.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExpenseItemRequest(
        LocalDate expenseDate,
        @Size(max = 50) String category,
        @NotNull(message = "明细金额不能为空")
        @DecimalMin(value = "0.0001", message = "明细金额必须大于 0")
        BigDecimal amount,
        @Size(max = 255) String remark
) {
}
