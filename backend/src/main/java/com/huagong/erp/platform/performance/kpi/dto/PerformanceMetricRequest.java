package com.huagong.erp.platform.performance.kpi.dto;

import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

public record PerformanceMetricRequest(
        @DecimalMin(value = "0.00", message = "权重不能为负") BigDecimal weight,
        @DecimalMin(value = "0.00", message = "目标值不能为负") BigDecimal defaultTarget,
        String direction,
        Integer status,
        String remark
) {
}
