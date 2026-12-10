package com.huagong.erp.platform.crm.customer.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CustomerView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long companyId,
        String name,
        String shortName,
        String type,
        String category,
        String level,
        String intentLevel,
        String source,
        String industry,
        String region,
        @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
        String ownerName,
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String employeeNo,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        String deptName,
        String lastFollowUpOwnerName,
        LocalDateTime lastFollowUpTime,
        String phone,
        String email,
        String taxNo,
        String address,
        BigDecimal creditLimit,
        Integer status,
        String remark,
        String poolStatus,
        LocalDateTime poolAt,
        String poolReason,
        LocalDateTime createdAt
) {
}
