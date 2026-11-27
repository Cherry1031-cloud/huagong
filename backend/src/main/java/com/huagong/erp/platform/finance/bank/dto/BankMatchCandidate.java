package com.huagong.erp.platform.finance.bank.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
