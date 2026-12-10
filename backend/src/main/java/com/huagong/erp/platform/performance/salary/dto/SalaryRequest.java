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
        @DecimalMin(value = "0.00", message = "社保基数不能为负")
        BigDecimal socialBase,
        @DecimalMin(value = "0.0000", message = "社保个人比例不能为负")
        BigDecimal socialRate,
        @DecimalMin(value = "0.00", message = "公积金基数不能为负")
        BigDecimal fundBase,
        @DecimalMin(value = "0.0000", message = "公积金个人比例不能为负")
        BigDecimal fundRate,
        @DecimalMin(value = "0.00", message = "绩效基数不能为负")
        BigDecimal performanceBase,
        Integer status,
        @Size(max = 500) String remark
) {
}
