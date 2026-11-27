package com.huagong.erp.platform.openapi.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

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
