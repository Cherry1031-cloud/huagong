package com.huagong.erp.platform.crm.customer.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record PoolLogView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String action,
        @JsonSerialize(using = ToStringSerializer.class) Long fromOwnerId,
        String fromOwnerName,
        @JsonSerialize(using = ToStringSerializer.class) Long toOwnerId,
        String toOwnerName,
        @JsonSerialize(using = ToStringSerializer.class) Long operatorId,
        String operatorName,
        String reason,
        LocalDateTime createdAt
) {
}
