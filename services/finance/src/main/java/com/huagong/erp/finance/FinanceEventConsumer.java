package com.huagong.erp.finance;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.events.EventConsumer;
import com.huagong.erp.common.events.EventEnvelope;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

/** Cross-service events consumed by finance. */
@Component
public class FinanceEventConsumer implements EventConsumer {

    private final FinanceService service;
    private final ObjectMapper json;

    public FinanceEventConsumer(FinanceService service, ObjectMapper json) {
        this.service = service;
        this.json = json;
    }

    @Override
    public boolean supports(String eventType) {
        return "contract.confirmed".equals(eventType);
    }

    @Override
    public void consume(EventEnvelope event) {
        JsonNode payload = json.readTree(event.payload());
        long contractId = requiredLong(payload, "id");
        long customerId = requiredLong(payload, "customerId");
        BigDecimal totalAmount = payload.path("totalAmount").decimalValue();
        if (totalAmount.signum() <= 0) {
            throw BizException.badRequest("合同金额必须大于 0");
        }
        service.createContractReceivable(contractId, payload.path("code").asText(""),
                customerId, totalAmount);
    }

    private long requiredLong(JsonNode payload, String field) {
        JsonNode node = payload.get(field);
        if (node == null || node.isNull()) {
            throw BizException.badRequest("事件缺少字段: " + field);
        }
        try {
            return Long.parseLong(node.asText());
        } catch (NumberFormatException ex) {
            throw BizException.badRequest("事件字段不是数字: " + field);
        }
    }
}
