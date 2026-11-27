package com.huagong.erp.platform.approval.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BatchApproveRequest(
        @NotEmpty(message = "请选择审批单") @Size(max = 50, message = "单次最多处理 50 条") List<Long> ids,
        @Size(max = 500) String comment,
        @NotNull(message = "请选择通过或驳回") Boolean approve
) {
}
