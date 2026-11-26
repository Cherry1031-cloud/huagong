package com.huagong.erp.platform.approval.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ApprovalInstanceView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String bizType,
        @JsonSerialize(using = ToStringSerializer.class) Long bizId,
        String bizNo,
        String title,
        BigDecimal amount,
        @JsonSerialize(using = ToStringSerializer.class) Long applicantId,
        String applicantName,
        String status,
        Integer currentStep,
        Integer totalSteps,
        LocalDateTime createdAt,
        LocalDateTime completedAt,
        boolean canApprove,
        List<ApprovalTaskView> tasks
) {
}
