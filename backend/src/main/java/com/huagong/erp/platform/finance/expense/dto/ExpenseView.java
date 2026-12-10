package com.huagong.erp.platform.finance.expense.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ExpenseView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long applicantId,
        String applicantName,
        String employeeNo,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        String title,
        LocalDate expenseDate,
        BigDecimal totalAmount,
        String status,
        String payee,
        String remark,
        LocalDateTime submittedAt,
        LocalDateTime approvedAt,
        LocalDateTime paidAt,
        LocalDateTime createdAt,
        List<ExpenseItemView> items
) {
}
