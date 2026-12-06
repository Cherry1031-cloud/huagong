package com.huagong.erp.sales.document;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class ItemMath {

    private static final int SCALE = 4;

    private ItemMath() {
    }

    public static Amounts compute(LineItemRequest item) {
        BigDecimal quantity = nz(item.quantity());
        BigDecimal price = nz(item.unitPrice());
        BigDecimal taxRate = nz(item.taxRate());
        BigDecimal discountRate = nz(item.discountRate());
        BigDecimal costPrice = nz(item.costPrice());
        BigDecimal gross = quantity.multiply(price);
        BigDecimal incl = gross.multiply(BigDecimal.ONE.subtract(discountRate))
                .setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal divisor = BigDecimal.ONE.add(taxRate);
        BigDecimal excl = divisor.signum() == 0
                ? incl : incl.divide(divisor, SCALE, RoundingMode.HALF_UP);
        BigDecimal tax = incl.subtract(excl);
        BigDecimal cost = quantity.multiply(costPrice).setScale(SCALE, RoundingMode.HALF_UP);
        return new Amounts(incl, excl, tax, cost);
    }

    public static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    public record Amounts(BigDecimal incl, BigDecimal excl, BigDecimal tax, BigDecimal cost) {
    }
}
