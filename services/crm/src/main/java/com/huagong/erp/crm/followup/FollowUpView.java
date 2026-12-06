package com.huagong.erp.crm.followup;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

public record FollowUpView(
        String id,
        String customerId,
        String customerName,
        String contactId,
        String contactName,
        String type,
        String content,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime nextTime,
        String ownerId,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
) {
}
