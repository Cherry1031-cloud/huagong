package com.huagong.erp.platform.performance.salary.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
        Integer status,
        String remark,
        LocalDateTime createdAt
) {
}
