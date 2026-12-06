package com.huagong.erp.common.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "service.outbox")
public record OutboxProperties(
        boolean enabled,
        long relayDelayMs,
        int batchSize,
        int maxAttempts,
        boolean pollSchemaTenants,
        String sinkUrl,
        String routes
) {

    public OutboxProperties {
        relayDelayMs = relayDelayMs <= 0 ? 5000 : relayDelayMs;
        batchSize = batchSize <= 0 ? 100 : batchSize;
        maxAttempts = maxAttempts <= 0 ? 10 : maxAttempts;
        sinkUrl = sinkUrl == null ? "" : sinkUrl.trim();
        routes = routes == null ? "" : routes.trim();
    }

    public boolean hasSinkUrl() {
        return !sinkUrl.isBlank();
    }

    public boolean hasRoutes() {
        return !routes.isBlank();
    }

    /**
     * Parses `event.type=http://a/internal/events|http://b/internal/events;...`.
     */
    public Map<String, List<String>> routeTargets() {
        Map<String, List<String>> parsed = new LinkedHashMap<>();
        if (routes.isBlank()) {
            return parsed;
        }
        for (String entry : routes.split(";")) {
            int split = entry.indexOf('=');
            if (split <= 0 || split == entry.length() - 1) {
                continue;
            }
            String eventType = entry.substring(0, split).trim();
            List<String> targets = new ArrayList<>();
            for (String target : entry.substring(split + 1).split("\\|")) {
                if (!target.isBlank()) {
                    targets.add(target.trim());
                }
            }
            if (!eventType.isBlank() && !targets.isEmpty()) {
                parsed.put(eventType, List.copyOf(targets));
            }
        }
        return parsed;
    }
}
