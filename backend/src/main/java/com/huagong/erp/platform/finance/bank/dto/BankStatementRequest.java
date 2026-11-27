package com.huagong.erp.platform.finance.bank.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record BankStatementRequest(
        @NotNull(message = "银行账户不能为空") Long bankAccountId,
        @NotNull(message = "交易日期不能为空") LocalDate transactionDate,
        @NotBlank(message = "收支方向不能为空") String direction,
        @NotNull(message = "金额不能为空")
        @DecimalMin(value = "0.0001", message = "金额必须大于 0")
        BigDecimal amount,
        @Size(max = 200) String counterparty,
        @Size(max = 255) String summary,
        @Size(max = 500) String remark
) {
}
