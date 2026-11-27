package com.huagong.erp.platform.crm.credit.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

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
