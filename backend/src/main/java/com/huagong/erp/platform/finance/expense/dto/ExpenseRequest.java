package com.huagong.erp.platform.finance.expense.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record ExpenseRequest(
        @NotBlank(message = "报销事由不能为空") @Size(max = 200) String title,
        LocalDate expenseDate,
        @Size(max = 100) String payee,
        Long companyId,
        @Size(max = 500) String remark,
        @Valid @NotEmpty(message = "报销明细不能为空") List<ExpenseItemRequest> items
) {
}
