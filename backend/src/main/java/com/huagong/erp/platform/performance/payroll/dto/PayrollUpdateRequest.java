package com.huagong.erp.platform.performance.payroll.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PayrollUpdateRequest(
        @DecimalMin(value = "0.00", message = "奖金不能为负") BigDecimal bonusAmount,
        @DecimalMin(value = "0.00", message = "扣款不能为负") BigDecimal deductionAmount,
        @Size(max = 500) String remark
) {
}
