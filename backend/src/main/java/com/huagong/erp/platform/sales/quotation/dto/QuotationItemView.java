package com.huagong.erp.platform.sales.quotation.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record QuotationItemView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        Integer lineNo,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        String spec,
        String unit,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal taxRate,
        BigDecimal discountRate,
        BigDecimal amountInclTax,
        BigDecimal amountExclTax,
        BigDecimal taxAmount,
        BigDecimal costPrice,
        BigDecimal costAmount,
        String remark
) {
}
