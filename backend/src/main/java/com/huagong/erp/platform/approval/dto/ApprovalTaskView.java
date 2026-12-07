package com.huagong.erp.platform.approval.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record ApprovalTaskView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        Integer stepNo,
        String roleCode,
        String approvalMode,
        String status,
        @JsonSerialize(using = ToStringSerializer.class) Long approverId,
        String approverName,
        String comment,
        LocalDateTime actedAt
) {
}
