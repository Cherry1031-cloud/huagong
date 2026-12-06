package com.huagong.erp.inventory;

import com.huagong.erp.common.outbox.OutboxWriter;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Component
public class InventoryEvents {

    private final OutboxWriter outbox;
    private final ObjectMapper json;

    public InventoryEvents(OutboxWriter outbox, ObjectMapper json) {
        this.outbox = outbox;
        this.json = json;
    }

    public void emit(String aggregateType, long id, String eventType, Map<?, ?> payload) {
        outbox.append(aggregateType, String.valueOf(id), eventType,
                json.writeValueAsString(payload));
    }
}
