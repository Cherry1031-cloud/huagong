package com.huagong.erp.platform.approval.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record FlowStepView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        Integer stepNo,
        String roleCode,
        String roleName,
        String approvalMode,
        String conditionOperator,
        BigDecimal conditionAmount,
        String conditionExpression
) {
}
