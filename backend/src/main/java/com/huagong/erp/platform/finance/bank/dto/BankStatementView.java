package com.huagong.erp.platform.finance.bank.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record BankStatementView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long bankAccountId,
        String bankAccountName,
        LocalDate transactionDate,
        String direction,
        BigDecimal amount,
        String counterparty,
        String summary,
        String externalId,
        String status,
        String matchedType,
        @JsonSerialize(using = ToStringSerializer.class) Long matchedId,
        String matchedNo,
        LocalDateTime matchedAt,
        String remark,
        LocalDateTime createdAt
) {
}
