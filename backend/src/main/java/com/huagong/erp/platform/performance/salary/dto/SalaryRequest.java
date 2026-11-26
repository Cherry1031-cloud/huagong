package com.huagong.erp.platform.performance.salary.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record SalaryRequest(
        @NotNull(message = "员工不能为空") Long userId,
        @NotNull(message = "基本工资不能为空")
        @DecimalMin(value = "0.00", message = "基本工资不能为负")
        BigDecimal baseSalary,
        Integer status,
        @Size(max = 500) String remark
) {
}
