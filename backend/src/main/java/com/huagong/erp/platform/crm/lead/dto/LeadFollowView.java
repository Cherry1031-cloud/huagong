package com.huagong.erp.platform.crm.lead.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record LeadFollowView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long leadId,
        String leadName,
        String content,
        LocalDateTime nextFollowTime,
        @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
        String ownerName,
        LocalDateTime createdAt
) {
}
