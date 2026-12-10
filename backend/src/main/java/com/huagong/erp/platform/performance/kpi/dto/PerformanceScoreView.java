package com.huagong.erp.platform.performance.kpi.dto;

import java.math.BigDecimal;

public record PerformanceScoreView(
        String metricCode,
        String metricName,
        BigDecimal actualValue,
        BigDecimal targetValue,
        BigDecimal score,
        BigDecimal weight,
        BigDecimal weightedScore
) {
}
