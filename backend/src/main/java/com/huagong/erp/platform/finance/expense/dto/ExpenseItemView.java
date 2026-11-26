package com.huagong.erp.platform.finance.expense.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
