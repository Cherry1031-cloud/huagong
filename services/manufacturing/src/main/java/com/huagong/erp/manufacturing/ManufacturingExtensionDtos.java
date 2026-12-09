package com.huagong.erp.manufacturing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ManufacturingExtensionDtos {

    private ManufacturingExtensionDtos() {
    }

    public record RoutingStepRequest(
            @NotNull Integer stepNo,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 100) String workCenter,
            BigDecimal setupMinutes,
            BigDecimal runMinutesUnit
    ) {
    }

    public record RoutingRequest(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            Long productId,
            @Size(max = 20) String version,
            @Size(max = 500) String remark,
            @NotEmpty List<RoutingStepRequest> steps
    ) {
    }

    public record RoutingView(
            String id, String code, String name, String productId, String version,
            String status, String remark, List<RoutingStepRequest> steps
    ) {
    }

    public record ScheduleRequest(
            LocalDate plannedStart,
            LocalDate plannedEnd,
            Integer priority
    ) {
    }

    public record OutsourcingRequest(
            @NotBlank @Size(max = 200) String operation,
            @NotBlank @Size(max = 200) String supplierName,
            @NotNull BigDecimal quantity,
            BigDecimal price,
            @Size(max = 500) String remark
    ) {
    }

    public record OutsourcingView(
            String id, String workOrderId, String operation, String supplierName,
            BigDecimal quantity, BigDecimal price, String status, String remark
    ) {
    }

    public record CostRequest(
            BigDecimal materialCost,
            BigDecimal laborCost,
            BigDecimal overheadCost
    ) {
    }

    public record BatchLinkRequest(
            @NotBlank @Size(max = 50) String sourceBatchNo,
            @NotBlank @Size(max = 50) String finishedBatchNo,
            @NotNull BigDecimal quantity
    ) {
    }
}
