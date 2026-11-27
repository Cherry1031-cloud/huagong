package com.huagong.erp.platform.finance.payable.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PaymentRecordView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        BigDecimal amount,
        LocalDate payDate,
        String method,
        String remark,
        LocalDateTime createdAt
) {
}
