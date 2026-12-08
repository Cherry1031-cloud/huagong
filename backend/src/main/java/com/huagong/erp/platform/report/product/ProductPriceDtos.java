package com.huagong.erp.platform.report.product;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ProductPriceDtos {

    private ProductPriceDtos() {
    }

    public record Entry(
            String id,
            String type,
            LocalDate date,
            String code,
            String batchNo,
            String productName,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal amount
    ) {
    }

    public record Summary(
            String productId,
            String productName,
            int year,
            BigDecimal purchaseQuantity,
            BigDecimal purchaseAmount,
            BigDecimal purchaseAverage,
            BigDecimal saleQuantity,
            BigDecimal saleAmount,
            BigDecimal saleAverage
    ) {
    }

    public record Ledger(Summary summary, List<Entry> entries) {
    }
}
