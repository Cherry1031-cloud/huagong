package com.huagong.erp.platform.crm.followup.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record WorkLogView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String customerName,
        String customerLevel,
        String customerIntent,
        String type,
        String content,
        LocalDateTime nextTime,
        @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
        String ownerName,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        String deptName,
        LocalDateTime createdAt
) {
}
