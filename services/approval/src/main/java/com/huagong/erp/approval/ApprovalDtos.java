package com.huagong.erp.approval;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.time.LocalDateTime;
import java.util.List;

public final class ApprovalDtos {

    private ApprovalDtos() {
    }

    public record StepRequest(
            Integer seq,
            @NotBlank String name,
            @NotBlank String approverType,
            @NotBlank String approverRef,
            String remark,
            String approvalMode,
            String conditionOperator,
            java.math.BigDecimal conditionAmount,
            String conditionExpression
    ) {
    }

    public record DefinitionRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotBlank String bizType,
            Integer status,
            String remark,
            @NotEmpty List<StepRequest> steps
    ) {
    }

    public record StepView(
            String id, Integer seq, String name, String approverType, String approverRef,
            String remark, String approvalMode, String conditionOperator,
            java.math.BigDecimal conditionAmount, String conditionExpression
    ) {
    }

    public record DefinitionView(
            String id, String code, String name, String bizType, Integer status,
            String remark, List<StepView> steps
    ) {
    }

    public record InstanceRequest(
            @NotBlank String definitionCode,
            Long bizId,
            String bizNo,
            @NotBlank String title,
            java.math.BigDecimal amount,
            String payload,
            String remark
    ) {
    }

    public record ActionRequest(String comment) {
    }

    public record TaskView(
            String id, String instanceId, String title, String bizType, String bizNo,
            String applicantId, Integer stepSeq, String stepName, String approverType,
            String approverRef, String approvalMode, String approverId, String status,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime actionAt,
            String comment,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record InstanceView(
            String id, String definitionId, String bizType, String bizId, String bizNo,
            String title, java.math.BigDecimal amount, String applicantId, String status,
            Integer currentStep,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime submittedAt,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime finishedAt,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<TaskView> tasks
    ) {
    }
}
