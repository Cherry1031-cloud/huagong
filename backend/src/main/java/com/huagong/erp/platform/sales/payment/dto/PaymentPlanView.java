package com.huagong.erp.platform.sales.payment.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PaymentPlanView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        Integer seq,
        LocalDate planDate,
        BigDecimal ratio,
        BigDecimal amount,
        BigDecimal receivedAmount,
        String status,
        String remark,
        LocalDateTime createdAt
) {
}
