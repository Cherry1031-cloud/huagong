package com.huagong.erp.platform.approval.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record FlowRequest(
        @NotBlank(message = "业务类型不能为空") String bizType,
        @NotBlank(message = "流程名称不能为空") @Size(max = 100) String name,
        @DecimalMin(value = "0.00", message = "金额阈值不能为负") BigDecimal minAmount,
        Integer enabled,
        @Size(max = 500) String remark,
        @Valid @NotEmpty(message = "审批步骤不能为空") List<FlowStepRequest> steps
) {
}
