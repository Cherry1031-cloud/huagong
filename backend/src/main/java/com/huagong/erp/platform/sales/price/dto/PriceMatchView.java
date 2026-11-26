package com.huagong.erp.platform.sales.price.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
