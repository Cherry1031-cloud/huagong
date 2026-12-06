package com.huagong.erp.common.events;

/**
 * Handles one or more event types. Consumption runs inside the inbox
 * transaction, so business writes and the inbox row commit together.
 */
public interface EventConsumer {

    boolean supports(String eventType);

    void consume(EventEnvelope event);
}
