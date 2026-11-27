package com.huagong.erp.platform.finance.ledger.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record AccountView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        String category,
        String direction,
        @JsonSerialize(using = ToStringSerializer.class) Long parentId,
        String parentName,
        Integer level,
        Integer status,
        String remark,
        LocalDateTime createdAt
) {
}
