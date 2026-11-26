package com.huagong.erp.platform.dashboard.dto;

import java.math.BigDecimal;

public record DashboardSummary(
        long customerCount,
        long newCustomerCount,
        long contractCount,
        BigDecimal contractAmount,
        BigDecimal receivableAmount,
        BigDecimal overdueAmount
) {
}
