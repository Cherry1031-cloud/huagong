package com.huagong.erp.platform.finance.ledger.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record VoucherView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        LocalDate voucherDate,
        String period,
        String status,
        String sourceType,
        String sourceNo,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        String remark,
        LocalDateTime postedAt,
        LocalDateTime createdAt,
        List<VoucherEntryView> entries
) {
}
