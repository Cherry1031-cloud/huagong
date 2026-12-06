package com.huagong.erp.common.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

/**
 * Logs every event and optionally POSTs it to an HTTP sink (for a future
 * message broker adapter or local test receiver).
 */
public class LoggingOutboxSink implements OutboxSink {

    private static final Logger log = LoggerFactory.getLogger(LoggingOutboxSink.class);

    private final OutboxProperties properties;
    private final RestClient restClient;

    public LoggingOutboxSink(OutboxProperties properties) {
        this.properties = properties;
        this.restClient = properties.hasSinkUrl() ? RestClient.create(properties.sinkUrl()) : null;
    }

    @Override
    public void publish(OutboxEvent event) {
        if (restClient != null) {
            restClient.post().uri("").body(event).retrieve().toBodilessEntity();
            return;
        }
        log.info("outbox event tenant={} type={} aggregate={} id={} payload={}",
                event.tenantId(), event.eventType(), event.aggregateType(),
                event.aggregateId(), event.payload());
    }
}
