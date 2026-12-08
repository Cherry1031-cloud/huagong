package com.huagong.erp.platform.finance.bank.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record BankAccountRequest(
        @NotBlank(message = "账户名称不能为空") @Size(max = 100) String name,
        @NotBlank(message = "银行账号不能为空") @Size(max = 50) String accountNo,
        @Size(max = 100) String bankName,
        @Size(max = 20) String glAccountCode,
        @Size(max = 10) String currency,
        BigDecimal openingBalance,
        Integer status,
        Long companyId,
        @Size(max = 500) String remark
) {
}
