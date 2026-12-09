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
            java.math.BigDecimal approvalRatio,
            Integer approvalCount,
            String conditionOperator,
            java.math.BigDecimal conditionAmount,
            String conditionExpression
    ) {
    }

    public record DefinitionRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotBlank String bizType,
            java.math.BigDecimal minAmount,
            Integer status,
            String remark,
            @NotEmpty List<StepRequest> steps
    ) {
    }

    public record StepView(
            String id, Integer seq, String name, String approverType, String approverRef,
            String remark, String approvalMode, java.math.BigDecimal approvalRatio,
            Integer approvalCount, String conditionOperator,
            java.math.BigDecimal conditionAmount, String conditionExpression
    ) {
    }

    public record DefinitionView(
            String id, String code, String name, String bizType,
            java.math.BigDecimal minAmount, Integer status,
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

    public record BizInstanceRequest(
            @NotBlank String bizType,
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

    public record LegacyFlowStepRequest(
            @NotBlank String roleCode,
            String approvalMode,
            String conditionOperator,
            java.math.BigDecimal conditionAmount,
            String conditionExpression
    ) {
    }

    public record LegacyFlowRequest(
            @NotBlank String bizType,
            @NotBlank String name,
            java.math.BigDecimal minAmount,
            Integer enabled,
            String remark,
            @NotEmpty List<LegacyFlowStepRequest> steps
    ) {
    }

    public record LegacyFlowStepView(
            String id, Integer stepNo, String roleCode, String roleName,
            String approvalMode, String conditionOperator,
            java.math.BigDecimal conditionAmount, String conditionExpression
    ) {
    }

    public record LegacyFlowView(
            String id, String bizType, String name, java.math.BigDecimal minAmount,
            Integer enabled, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<LegacyFlowStepView> steps
    ) {
    }

    public record BatchRequest(@NotEmpty List<Long> ids, Boolean approve, String comment) {
    }

    public record LegacyTaskView(
            String id, Integer stepNo, String roleCode, String approvalMode,
            String status, String approverId, String approverName,
            String comment,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime actedAt
    ) {
    }

    public record LegacyInstanceView(
            String id, String bizType, String bizId, String bizNo, String title,
            java.math.BigDecimal amount, String applicantId, String applicantName,
            String status, Integer currentStep, Integer totalSteps,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime completedAt,
            boolean canApprove, List<LegacyTaskView> tasks
    ) {
    }
}
