package com.huagong.erp.platform.approval.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record FlowStepRequest(
        @NotBlank(message = "审批角色不能为空") @Size(max = 50) String roleCode,
        @Pattern(regexp = "ANY|ALL|RATIO|COUNT", message = "审批方式只能是 ANY/ALL/RATIO/COUNT")
        String approvalMode,
        BigDecimal approvalRatio,
        Integer approvalCount,
        @Size(max = 20) String conditionOperator,
        BigDecimal conditionAmount,
        @Size(max = 500) String conditionExpression
) {
}
