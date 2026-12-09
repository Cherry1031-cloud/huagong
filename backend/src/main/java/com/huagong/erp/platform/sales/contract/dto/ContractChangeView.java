package com.huagong.erp.platform.sales.contract.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record ContractChangeView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String changeType,
        String sourceType,
        @JsonSerialize(using = ToStringSerializer.class) Long sourceId,
        String summary,
        @JsonSerialize(using = ToStringSerializer.class) Long operatorId,
        String operatorName,
        LocalDateTime createdAt
) {
}
