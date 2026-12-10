package com.huagong.erp.platform.performance.kpi.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record PerformanceTargetView(
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String metricCode,
        BigDecimal targetValue
) {
}
