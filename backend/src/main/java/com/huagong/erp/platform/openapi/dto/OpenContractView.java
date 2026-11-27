package com.huagong.erp.platform.openapi.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record OpenContractView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String title,
        String customerName,
        String status,
        String currency,
        BigDecimal totalAmount,
        BigDecimal baseTotalAmount,
        LocalDate signDate
) {
}
