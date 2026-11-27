package com.huagong.erp.platform.sales.price.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record PriceMatchView(
        @JsonSerialize(using = ToStringSerializer.class) Long policyId,
        String policyName,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        BigDecimal listPrice,
        BigDecimal discountRate,
        BigDecimal finalPrice
) {
}
