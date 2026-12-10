package com.huagong.erp.platform.performance.salary.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SalaryView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long userId,
        String username,
        String realName,
        BigDecimal baseSalary,
        BigDecimal socialBase,
        BigDecimal socialRate,
        BigDecimal fundBase,
        BigDecimal fundRate,
        BigDecimal performanceBase,
        Integer status,
        String remark,
        LocalDateTime createdAt
) {
}
