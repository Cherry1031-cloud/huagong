package com.huagong.erp.sales.document;

import java.math.BigDecimal;

public record LineItemView(
        String id,
        Integer lineNo,
        String productId,
        String contractItemId,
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
