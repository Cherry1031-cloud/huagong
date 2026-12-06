package com.huagong.erp.sales.document;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public record DocumentTotals(
        BigDecimal amountExclTax,
        BigDecimal taxAmount,
        BigDecimal amountInclTax,
        BigDecimal costAmount,
        BigDecimal totalAmount,
        BigDecimal grossProfit
) {

    public static DocumentTotals of(List<ItemMath.Amounts> items, BigDecimal freight,
                                    BigDecimal discount) {
        BigDecimal excl = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        BigDecimal incl = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        for (ItemMath.Amounts item : items) {
            excl = excl.add(item.excl());
            tax = tax.add(item.tax());
            incl = incl.add(item.incl());
            cost = cost.add(item.cost());
        }
        BigDecimal total = incl.add(ItemMath.nz(freight)).subtract(ItemMath.nz(discount))
                .setScale(4, RoundingMode.HALF_UP);
        return new DocumentTotals(excl, tax, incl, cost, total, incl.subtract(cost));
    }
}
