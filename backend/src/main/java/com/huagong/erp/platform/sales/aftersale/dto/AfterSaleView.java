package com.huagong.erp.platform.sales.aftersale.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;
import java.util.List;

public record AfterSaleView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long companyId,
        String companyName,
        String ticketNo,
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String customerName,
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String contractCode,
        String type,
        String status,
        String inventoryStatus,
        java.math.BigDecimal laborHours,
        java.math.BigDecimal laborRate,
        java.math.BigDecimal partsCost,
        java.math.BigDecimal otherCost,
        java.math.BigDecimal repairCost,
        String description,
        String resolution,
        @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
        String ownerName,
        LocalDateTime createdAt,
        List<AfterSaleItemView> items
) {
}
