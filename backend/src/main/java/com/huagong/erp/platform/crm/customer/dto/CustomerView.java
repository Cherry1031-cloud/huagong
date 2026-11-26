package com.huagong.erp.platform.crm.customer.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CustomerView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        String shortName,
        String type,
        String category,
        String level,
        String source,
        String industry,
        String region,
        @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
        String ownerName,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        String deptName,
        String phone,
        String email,
        String taxNo,
        String address,
        BigDecimal creditLimit,
        Integer status,
        String remark,
        LocalDateTime createdAt
) {
}
