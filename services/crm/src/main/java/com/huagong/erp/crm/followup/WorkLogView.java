package com.huagong.erp.crm.followup;

import java.time.LocalDateTime;

public record WorkLogView(
        String id,
        String customerId,
        String customerName,
        String customerLevel,
        String customerIntent,
        String type,
        String content,
        LocalDateTime nextTime,
        String ownerId,
        String ownerName,
        String deptId,
        String deptName,
        LocalDateTime createdAt
) {
}
