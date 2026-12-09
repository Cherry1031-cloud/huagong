package com.huagong.erp.manufacturing;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ManufacturingDtos {

    private ManufacturingDtos() {
    }

    public record BomItemRequest(
            Long componentId,
            Long subBomId,
            @NotBlank @Size(max = 200) String componentName,
            @NotNull BigDecimal quantity,
            BigDecimal lossRate,
            @Size(max = 500) String remark
    ) {
    }

    public record BomRequest(
            @NotBlank @Size(max = 50) String code,
            Long productId,
            @NotBlank @Size(max = 200) String productName,
            @NotBlank @Size(max = 20) String version,
            @Size(max = 500) String remark,
            @NotEmpty List<BomItemRequest> items
    ) {
    }

    public record BomItemView(
            String id, String componentId, String componentName, BigDecimal quantity,
            BigDecimal lossRate, String remark
    ) {
    }

    public record BomView(
            String id, String code, String productId, String productName, String version,
            String status, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<BomItemView> items
    ) {
    }

    public record ExplodedItemView(
            String componentId, String componentName, BigDecimal quantity,
            int level, String bomId
    ) {
    }

    public record WorkOrderRequest(
            @NotNull Long bomId,
            @NotNull BigDecimal plannedQuantity,
            LocalDate plannedStart,
            LocalDate plannedEnd,
            @Size(max = 500) String remark
    ) {
    }

    public record WorkOrderMaterialView(
            String id, String componentId, String componentName,
            BigDecimal requiredQuantity, BigDecimal issuedQuantity
    ) {
    }

    public record WorkOrderView(
            String id, String code, String bomId, String productId, String productName,
            BigDecimal plannedQuantity, BigDecimal completedQuantity, String status,
            LocalDate plannedStart, LocalDate plannedEnd, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<WorkOrderMaterialView> materials
    ) {
    }

    public record IssueRequest(
            @NotNull Long componentId,
            @NotNull BigDecimal quantity,
            @Size(max = 500) String remark
    ) {
    }

    public record CompleteRequest(
            @NotNull BigDecimal completedQuantity
    ) {
    }
}
