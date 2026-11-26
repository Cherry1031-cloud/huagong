package com.huagong.erp.platform.finance.receivable.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReceivableView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String contractCode,
        String contractTitle,
        String customerName,
        Integer seq,
        LocalDate planDate,
        BigDecimal amount,
        BigDecimal receivedAmount,
        BigDecimal outstandingAmount,
        String status,
        String remark
) {
}
