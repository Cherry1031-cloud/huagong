package com.huagong.erp.platform.crm.lead.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record LeadView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long companyId,
        String companyName,
        String name,
        String contact,
        String phone,
        String email,
        String source,
        String status,
        @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
        String ownerName,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        String deptName,
        LocalDateTime nextFollowTime,
        @JsonSerialize(using = ToStringSerializer.class) Long convertedCustomerId,
        String remark,
        LocalDateTime createdAt
) {
}
