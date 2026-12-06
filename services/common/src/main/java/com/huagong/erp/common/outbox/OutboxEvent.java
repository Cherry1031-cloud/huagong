package com.huagong.erp.common.outbox;

import java.time.LocalDateTime;

public record OutboxEvent(
        long id,
        long tenantId,
        String isolationMode,
        String aggregateType,
        String aggregateId,
        String eventType,
        String payload,
        String status,
        int attempts,
        String lastError,
        LocalDateTime createdAt,
        LocalDateTime publishedAt
) {
}
