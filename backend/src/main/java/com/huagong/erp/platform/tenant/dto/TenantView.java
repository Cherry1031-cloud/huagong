package com.huagong.erp.platform.tenant.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record TenantView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        String plan,
        Integer maxUsers,
        String logoUrl,
        String themeColor,
        String domain,
        String billingEmail,
        String billingPhone,
        Boolean autoRenew,
        Boolean autoCharge,
        String paymentCustomerId,
        Boolean requireMfa,
        Integer status,
        LocalDate expireAt,
        String remark,
        LocalDateTime createdAt
) {
}
