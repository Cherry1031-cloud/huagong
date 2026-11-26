package com.huagong.erp.platform.inventory.transfer.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record TransferView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long fromWarehouseId,
        String fromWarehouseName,
        @JsonSerialize(using = ToStringSerializer.class) Long toWarehouseId,
        String toWarehouseName,
        LocalDate bizDate,
        String status,
        BigDecimal totalQuantity,
        BigDecimal totalAmount,
        String remark,
        LocalDateTime createdAt,
        List<TransferItemView> items
) {
}
