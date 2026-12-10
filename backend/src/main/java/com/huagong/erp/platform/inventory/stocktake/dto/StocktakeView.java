package com.huagong.erp.platform.inventory.stocktake.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record StocktakeView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long warehouseId,
        String warehouseName,
        LocalDate bizDate,
        String status,
        BigDecimal totalQuantity,
        BigDecimal diffQuantity,
        String remark,
        String employeeName,
        String employeeNo,
        LocalDateTime createdAt,
        List<StocktakeItemView> items
) {
}
