package com.huagong.erp.platform.dashboard.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record LowStockItem(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        BigDecimal quantity,
        BigDecimal safetyStock
) {
}
