package com.huagong.erp.platform.openapi.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record OpenReceivableView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String contractCode,
        String customerName,
        LocalDate planDate,
        BigDecimal amount,
        BigDecimal receivedAmount,
        BigDecimal outstandingAmount,
        String status
) {
}
