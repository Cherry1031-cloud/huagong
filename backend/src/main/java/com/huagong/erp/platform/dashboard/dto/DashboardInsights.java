package com.huagong.erp.platform.dashboard.dto;

import java.math.BigDecimal;
import java.util.List;

public record DashboardInsights(
        List<TrendPoint> salesTrend,
        List<TrendPoint> purchaseTrend,
        List<AgingBucket> receivableAging,
        List<LowStockItem> lowStock,
        BigDecimal inventoryValue,
        BigDecimal monthSalesAmount,
        BigDecimal monthPurchaseAmount,
        BigDecimal monthGrossProfit,
        BigDecimal monthCommissionAmount
) {
}
