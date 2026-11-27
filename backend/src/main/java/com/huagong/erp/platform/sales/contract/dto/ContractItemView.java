package com.huagong.erp.platform.sales.contract.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ContractItemView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        Integer lineNo,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        String spec,
        String unit,
        BigDecimal quantity,
        BigDecimal deliveredQuantity,
        BigDecimal unitPrice,
        BigDecimal taxRate,
        BigDecimal discountRate,
        BigDecimal amountInclTax,
        BigDecimal amountExclTax,
        BigDecimal taxAmount,
        BigDecimal costPrice,
        BigDecimal costAmount,
        LocalDate deliveryDate,
        String remark
) {
}
