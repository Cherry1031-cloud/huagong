package com.huagong.erp.platform.notification.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record NotificationView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String type,
        String title,
        String content,
        String bizType,
        @JsonSerialize(using = ToStringSerializer.class) Long bizId,
        String level,
        Integer readFlag,
        LocalDateTime createdAt
) {
}
