package com.huagong.erp.platform.dashboard.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ShippedUnreceivedItem(
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String code,
        String title,
        String customerName,
        BigDecimal deliveredAmount,
        BigDecimal receivedAmount,
        BigDecimal unpaidAmount,
        LocalDate lastDeliveryDate
) {
}
