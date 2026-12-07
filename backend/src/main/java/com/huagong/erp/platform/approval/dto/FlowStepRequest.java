package com.huagong.erp.platform.approval.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record FlowStepRequest(
        @NotBlank(message = "审批角色不能为空") @Size(max = 50) String roleCode,
        @Size(max = 20) String conditionOperator,
        BigDecimal conditionAmount
) {
}
