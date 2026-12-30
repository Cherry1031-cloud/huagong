package com.huagong.erp.platform.inventory.batch.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record BatchView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productCode,
        String productName,
        @JsonSerialize(using = ToStringSerializer.class) Long warehouseId,
        String warehouseName,
        String batchNo,
        LocalDate productionDate,
        LocalDate expiryDate,
        BigDecimal quantity,
        BigDecimal unitCost,
        BigDecimal amount,
        Long daysToExpiry,
        String status,
        String qualityStatus
) {
}
