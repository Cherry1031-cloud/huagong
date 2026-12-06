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
        return "contract.confirmed".equals(eventType)
                || "purchase_order.received".equals(eventType)
                || "delivery.confirmed".equals(eventType);
    }

    @Override
    public void consume(EventEnvelope event) {
        if ("purchase_order.received".equals(event.eventType())) {
            consumePurchaseReceived(event);
            return;
        }
        if ("delivery.confirmed".equals(event.eventType())) {
            consumeDeliveryConfirmed(event);
            return;
        }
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

    private void consumeDeliveryConfirmed(EventEnvelope event) {
        JsonNode payload = json.readTree(event.payload());
        long deliveryId = requiredLong(payload, "id");
        long customerId = requiredLong(payload, "customerId");
        BigDecimal totalAmount = decimal(payload, "totalAmount");
        BigDecimal totalCost = decimal(payload, "totalCost");
        if (totalAmount.signum() < 0 || totalCost.signum() < 0) {
            throw BizException.badRequest("发货金额/成本不能为负数");
        }
        service.postDeliveryRevenue(deliveryId, payload.path("code").asText(""),
                customerId, totalAmount, totalCost);
    }

    private void consumePurchaseReceived(EventEnvelope event) {
        JsonNode payload = json.readTree(event.payload());
        long orderId = requiredLong(payload, "id");
        long supplierId = requiredLong(payload, "supplierId");
        BigDecimal amount = BigDecimal.ZERO;
        for (JsonNode line : payload.path("lines")) {
            BigDecimal quantity = decimal(line, "quantity");
            BigDecimal unitPrice = decimal(line, "unitPrice");
            amount = amount.add(quantity.multiply(unitPrice));
        }
        if (amount.signum() < 0) {
            throw BizException.badRequest("采购到货金额不能为负数");
        }
        if (amount.signum() == 0) {
            return;
        }
        String supplierName = payload.path("supplierName").asText("");
        if (supplierName.isBlank()) {
            supplierName = "供应商" + supplierId;
        }
        service.createEstimatedFromReceipt(event.eventId(), orderId,
                payload.path("code").asText(""), supplierId, supplierName, amount);
    }

    private BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return BigDecimal.ZERO;
        }
        if (value.isNumber()) {
            return value.decimalValue();
        }
        try {
            return new BigDecimal(value.asText());
        } catch (NumberFormatException ex) {
            throw BizException.badRequest("事件字段不是数字: " + field);
        }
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
