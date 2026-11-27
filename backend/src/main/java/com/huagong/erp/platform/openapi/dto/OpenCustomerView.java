package com.huagong.erp.platform.openapi.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record OpenCustomerView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        String level,
        String phone,
        Integer status,
        LocalDateTime createdAt
) {
}
