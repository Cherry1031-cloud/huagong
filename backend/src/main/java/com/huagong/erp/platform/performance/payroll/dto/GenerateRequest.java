package com.huagong.erp.platform.performance.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record GenerateRequest(
        @NotBlank(message = "工资月份不能为空")
        @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "工资月份格式应为 YYYY-MM")
        String period
) {
}
