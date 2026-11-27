package com.huagong.erp.platform.tenant.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record TenantBillView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long tenantId,
        String billNo,
        String plan,
        Integer seats,
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal amount,
        String status,
        LocalDateTime paidAt,
        LocalDateTime notifiedAt,
        boolean overdue,
        String remark,
        LocalDateTime createdAt
) {
}
