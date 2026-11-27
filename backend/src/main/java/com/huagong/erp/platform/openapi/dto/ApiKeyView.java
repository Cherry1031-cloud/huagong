package com.huagong.erp.platform.openapi.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record ApiKeyView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        String accessKey,
        String scopes,
        Integer status,
        LocalDateTime lastUsedAt,
        Long requestCount,
        String remark,
        LocalDateTime createdAt
) {
}
