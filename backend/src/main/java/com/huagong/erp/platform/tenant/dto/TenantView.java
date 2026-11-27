package com.huagong.erp.platform.tenant.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record TenantView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        Integer status,
        LocalDate expireAt,
        String remark,
        LocalDateTime createdAt
) {
}
