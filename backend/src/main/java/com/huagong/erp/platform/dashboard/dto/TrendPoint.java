package com.huagong.erp.platform.dashboard.dto;

import java.math.BigDecimal;

public record TrendPoint(String month, BigDecimal amount, BigDecimal grossProfit) {
}
