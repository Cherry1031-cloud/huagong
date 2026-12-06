package com.huagong.erp.crm.lead;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

public record LeadView(
        String id,
        String companyId,
        String name,
        String contact,
        String phone,
        String email,
        String source,
        String status,
        String ownerId,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime nextFollowTime,
        String convertedCustomerId,
        String remark,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
) {
}
