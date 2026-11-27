package com.huagong.erp.platform.tenant.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentOrderView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long billId,
        String orderNo,
        String channel,
        BigDecimal amount,
        String status,
        String payUrl,
        LocalDateTime paidAt,
        LocalDateTime createdAt
) {
}
