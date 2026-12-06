package com.huagong.erp.common.events;

import com.huagong.erp.common.api.BizException;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class EventConsumerRegistry {

    private final List<EventConsumer> consumers;

    public EventConsumerRegistry(List<EventConsumer> consumers) {
        this.consumers = consumers == null ? List.of() : List.copyOf(consumers);
    }

    public void consume(EventEnvelope event) {
        List<EventConsumer> handlers = consumers.stream()
                .filter(consumer -> consumer.supports(event.eventType()))
                .toList();
        if (handlers.isEmpty()) {
            throw BizException.badRequest("未注册事件处理器: " + event.eventType());
        }
        for (EventConsumer handler : handlers) {
            handler.consume(event);
        }
    }
}
