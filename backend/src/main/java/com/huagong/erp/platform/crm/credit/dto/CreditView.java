package com.huagong.erp.platform.crm.credit.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record CreditView(
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String customerName,
        BigDecimal creditLimit,
        BigDecimal usedAmount,
        BigDecimal availableAmount,
        BigDecimal overdueAmount,
        long unpaidCount
) {
}
