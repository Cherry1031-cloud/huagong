package com.huagong.erp.platform.performance.kpi.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record PerformanceMetricView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        String dataSource,
        String unit,
        BigDecimal weight,
        BigDecimal defaultTarget,
        String direction,
        Integer status,
        String remark,
        Boolean salesOnly
) {
}
