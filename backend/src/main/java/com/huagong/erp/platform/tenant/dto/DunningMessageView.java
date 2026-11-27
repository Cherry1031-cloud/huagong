package com.huagong.erp.platform.tenant.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record DunningMessageView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long billId,
        String channel,
        String recipient,
        String status,
        Integer attempts,
        String deliveryStatus,
        String lastError,
        LocalDateTime nextAttemptAt,
        LocalDateTime sentAt,
        LocalDateTime createdAt
) {
}
