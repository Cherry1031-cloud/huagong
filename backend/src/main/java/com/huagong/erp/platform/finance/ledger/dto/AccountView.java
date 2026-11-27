package com.huagong.erp.platform.finance.ledger.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
