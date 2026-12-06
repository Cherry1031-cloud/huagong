package com.huagong.erp.common.outbox;

import com.huagong.erp.common.events.EventEnvelope;
import com.huagong.erp.common.tenant.ServiceTenantProperties;
import com.huagong.erp.common.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

/**
 * Delivers events to consumer services over internal HTTP, driven by the
 * `service.outbox.routes` map. A failed delivery throws so the outbox relay
 * retries and eventually marks the row FAILED (dead letter).
 */
public class HttpOutboxSink implements OutboxSink {

    private static final Logger log = LoggerFactory.getLogger(HttpOutboxSink.class);

    private final OutboxProperties properties;
    private final Map<String, List<String>> routes;
    private final ServiceTenantProperties tenantProperties;
    private final ObjectMapper json;
    private final String internalToken;
    private final RestClient client = RestClient.create();

    public HttpOutboxSink(OutboxProperties properties,
                          ServiceTenantProperties tenantProperties,
                          ObjectMapper json, String internalToken) {
        this.properties = properties;
        this.routes = properties.routeTargets();
        this.tenantProperties = tenantProperties;
        this.json = json;
        this.internalToken = internalToken;
    }

    @Override
    public void publish(OutboxEvent event) {
        List<String> targets = routes.get(event.eventType());
        if (targets == null || targets.isEmpty()) {
            log.info("outbox event tenant={} type={} aggregate={} id={} payload={}",
                    event.tenantId(), event.eventType(), event.aggregateType(),
                    event.aggregateId(), event.payload());
            return;
        }
        EventEnvelope envelope = new EventEnvelope(
                tenantProperties.requireServiceName(), event.id(), event.eventType(),
                event.aggregateType(), event.aggregateId(), event.payload(),
                event.createdAt() == null ? null : event.createdAt().toString());
        for (String target : targets) {
            String response = client.post()
                    .uri(target)
                    .header("X-Internal-Token", internalToken)
                    .header("X-Tenant-Id", String.valueOf(event.tenantId()))
                    .header("X-Tenant-Isolation",
                            event.isolationMode() == null ? TenantContext.SHARED
                                    : event.isolationMode())
                    .body(envelope)
                    .retrieve()
                    .body(String.class);
            String code = extractCode(response);
            if (!"0000".equals(code)) {
                throw new IllegalStateException("consumer rejected " + event.eventType()
                        + " at " + target + ": code=" + code);
            }
        }
    }

    private String extractCode(String response) {
        if (response == null || response.isBlank()) {
            return null;
        }
        try {
            return json.readTree(response).path("code").asText(null);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
