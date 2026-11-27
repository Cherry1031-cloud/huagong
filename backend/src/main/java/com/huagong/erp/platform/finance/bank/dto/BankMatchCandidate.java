package com.huagong.erp.platform.finance.bank.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record BankMatchCandidate(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        LocalDate voucherDate,
        String sourceNo,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        String remark
) {
}
