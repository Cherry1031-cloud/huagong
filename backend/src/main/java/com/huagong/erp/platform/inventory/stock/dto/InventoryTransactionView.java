package com.huagong.erp.platform.inventory.stock.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record InventoryTransactionView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String bizType,
        String bizNo,
        String batchNo,
        LocalDate expiryDate,
        String direction,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        @JsonSerialize(using = ToStringSerializer.class) Long warehouseId,
        String warehouseName,
        BigDecimal quantity,
        BigDecimal beforeQty,
        BigDecimal afterQty,
        BigDecimal unitPrice,
        BigDecimal unitCost,
        BigDecimal costAmount,
        LocalDateTime occurredAt
) {
}
