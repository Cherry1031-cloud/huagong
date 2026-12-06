package com.huagong.erp.common.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "service.outbox")
public record OutboxProperties(
        boolean enabled,
        long relayDelayMs,
        int batchSize,
        int maxAttempts,
        boolean pollSchemaTenants,
        String sinkUrl
) {

    public OutboxProperties {
        relayDelayMs = relayDelayMs <= 0 ? 5000 : relayDelayMs;
        batchSize = batchSize <= 0 ? 100 : batchSize;
        maxAttempts = maxAttempts <= 0 ? 10 : maxAttempts;
        sinkUrl = sinkUrl == null ? "" : sinkUrl.trim();
    }

    public boolean hasSinkUrl() {
        return !sinkUrl.isBlank();
    }
}
