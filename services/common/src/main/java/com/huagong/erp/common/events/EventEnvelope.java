package com.huagong.erp.common.events;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Cross-service event delivered by the outbox relay. Tenant identity travels
 * in headers, never in the body.
 */
public record EventEnvelope(
        @NotBlank String sourceService,
        @Positive long eventId,
        @NotBlank String eventType,
        String aggregateType,
        String aggregateId,
        @NotNull String payload,
        String occurredAt
) {
}
