package com.huagong.erp.platform.tenant.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
