package com.huagong.erp.platform.inventory.location.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record LocationView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long warehouseId,
        String warehouseName,
        String temperatureZone,
        String isolationType,
        String code,
        String name,
        Integer status,
        String remark,
        LocalDateTime createdAt
) {
}
