package com.huagong.erp.platform.manufacturing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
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
            @Size(max = 20) String version,
            @Size(max = 500) String remark,
            @NotEmpty List<BomItemRequest> items
    ) {
    }

    public record WorkOrderRequest(
            @NotNull Long bomId,
            Long routingId,
            Long warehouseId,
            @NotNull BigDecimal plannedQuantity,
            LocalDate plannedStart,
            LocalDate plannedEnd,
            Integer priority,
            @Size(max = 500) String remark
    ) {
    }

    public record IssueRequest(@NotNull Long componentId, @NotNull BigDecimal quantity,
                               @Size(max = 500) String remark) {
    }

    public record CompleteRequest(@NotNull BigDecimal completedQuantity,
                                  @Size(max = 50) String finishedBatchNo,
                                  @Size(max = 50) String sourceBatchNo) {
    }

    public record ScheduleRequest(LocalDate plannedStart, LocalDate plannedEnd, Integer priority) {
    }

    public record CostRequest(BigDecimal materialCost, BigDecimal laborCost,
                              BigDecimal overheadCost) {
    }

    public record OutsourcingRequest(@NotBlank String operation, @NotBlank String supplierName,
                                     @NotNull BigDecimal quantity, BigDecimal price,
                                     @Size(max = 500) String remark) {
    }

    public record RoutingStepRequest(@NotNull Integer stepNo, @NotBlank String name,
                                     String workCenter, BigDecimal setupMinutes,
                                     BigDecimal runMinutesUnit) {
    }

    public record RoutingRequest(@NotBlank String code, @NotBlank String name, Long productId,
                                 String version, String remark,
                                 @NotEmpty List<RoutingStepRequest> steps) {
    }
}
