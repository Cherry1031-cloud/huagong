package com.huagong.erp.platform.integration.webhook.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record WebhookView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        String channel,
        String webhookUrl,
        boolean hasSecret,
        String events,
        Integer enabled,
        String remark,
        LocalDateTime createdAt
) {
}
