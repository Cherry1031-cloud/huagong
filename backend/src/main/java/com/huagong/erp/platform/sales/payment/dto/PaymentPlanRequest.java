package com.huagong.erp.platform.sales.payment.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PaymentPlanRequest(
        @NotNull(message = "计划日期不能为空") LocalDate planDate,
        @DecimalMin(value = "0.0000", message = "比例不能为负")
        @DecimalMax(value = "100.0000", message = "比例不能超过 100")
        BigDecimal ratio,
        @NotNull(message = "计划金额不能为空")
        @DecimalMin(value = "0.0001", message = "计划金额必须大于 0")
        BigDecimal amount,
        @Size(max = 500) String remark
) {
}
