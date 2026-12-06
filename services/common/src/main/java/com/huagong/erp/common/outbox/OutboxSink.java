package com.huagong.erp.common.outbox;

/**
 * Destination for published outbox events. The default implementation logs;
 * a message queue adapter will replace it when the platform provides one.
 */
public interface OutboxSink {

    void publish(OutboxEvent event);
}
