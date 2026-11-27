package com.huagong.erp.platform.finance.bank.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BankAccountView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        String accountNo,
        String bankName,
        String glAccountCode,
        String currency,
        BigDecimal openingBalance,
        Integer status,
        String remark,
        LocalDateTime createdAt
) {
}
