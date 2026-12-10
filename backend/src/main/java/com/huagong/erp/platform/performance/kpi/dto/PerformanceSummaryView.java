package com.huagong.erp.platform.performance.kpi.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.util.List;

public record PerformanceSummaryView(
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String employeeNo,
        String employeeName,
        String deptName,
        String period,
        BigDecimal totalScore,
        String grade,
        BigDecimal coefficient,
        BigDecimal performanceBase,
        BigDecimal performanceAmount,
        String status,
        List<PerformanceScoreView> scores
) {
}
