package com.huagong.erp.platform.finance.expense.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExpenseItemView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        LocalDate expenseDate,
        String category,
        BigDecimal amount,
        String remark
) {
}
