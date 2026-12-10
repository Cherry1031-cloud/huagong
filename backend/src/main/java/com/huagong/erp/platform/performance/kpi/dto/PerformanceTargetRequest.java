package com.huagong.erp.platform.performance.kpi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record PerformanceTargetRequest(
        @NotNull(message = "员工不能为空") Long employeeId,
        @NotBlank(message = "考核周期不能为空") String period,
        @NotBlank(message = "指标不能为空") String metricCode,
        @NotNull(message = "目标值不能为空") BigDecimal targetValue
) {
}
