package com.huagong.erp.inventory;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.events.EventConsumer;
import com.huagong.erp.common.events.EventEnvelope;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.inventory.stock.StockService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Creates stock-in/out documents from purchase and sales events. */
@Component
public class InventoryEventConsumer implements EventConsumer {

    private final StockService stockService;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public InventoryEventConsumer(StockService stockService, JdbcTemplate jdbc,
                                  ObjectMapper json) {
        this.stockService = stockService;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public boolean supports(String eventType) {
        return "purchase_order.received".equals(eventType)
                || "delivery.confirmed".equals(eventType)
                || "return.confirmed".equals(eventType)
                || "purchase_return.confirmed".equals(eventType);
    }

    @Override
    public void consume(EventEnvelope event) {
        JsonNode payload = json.readTree(event.payload());
        long warehouseId = requiredLong(payload, "warehouseId");
        String code = payload.path("code").asText("");
        List<InventoryDtos.StockItemRequest> items = switch (event.eventType()) {
            case "purchase_order.received" ->
                    items(payload, "采购到货", true, "unitPrice", false);
            case "delivery.confirmed" ->
                    items(payload, "销售发货", false, "costAmount", true);
            case "return.confirmed" ->
                    items(payload, "销售退货", false, "amount", true);
            case "purchase_return.confirmed" ->
                    items(payload, "采购退货", false, "unitPrice", false);
            default -> throw BizException.badRequest(
                    "不支持的事件类型: " + event.eventType());
        };
        if (items.isEmpty()) {
            throw BizException.badRequest("事件没有可入库/出库的明细");
        }
        String remark = event.eventType() + " " + code;
        switch (event.eventType()) {
            case "purchase_order.received", "return.confirmed" -> {
                long id = stockService.createIn(new InventoryDtos.StockInRequest(
                        warehouseId, LocalDate.now(), remark, items));
                stockService.confirmIn(id);
            }
            case "delivery.confirmed", "purchase_return.confirmed" -> {
                long id = stockService.createOut(new InventoryDtos.StockOutRequest(
                        warehouseId, LocalDate.now(), remark, items));
                stockService.confirmOut(id);
            }
            default -> throw BizException.badRequest(
                    "不支持的事件类型: " + event.eventType());
        }
    }

    private List<InventoryDtos.StockItemRequest> items(JsonNode payload, String label,
                                                       boolean hasName, String priceField,
                                                       boolean derivePrice) {
        List<InventoryDtos.StockItemRequest> items = new ArrayList<>();
        for (JsonNode line : payload.path("lines")) {
            long productId = requiredLong(line, "productId");
            BigDecimal quantity = decimal(line, "quantity");
            if (quantity.signum() <= 0) {
                throw BizException.badRequest(label + "数量必须大于 0");
            }
            String productName = hasName
                    ? line.path("productName").asText("")
                    : productName(productId);
            BigDecimal price = decimal(line, priceField);
            BigDecimal unitPrice = derivePrice
                    ? price.divide(quantity, 4, RoundingMode.HALF_UP) : price;
            items.add(new InventoryDtos.StockItemRequest(productId, productName, null,
                    null, null, null, quantity, unitPrice, label + "自动生成"));
        }
        return items;
    }

    private String productName(long productId) {
        List<String> names = jdbc.queryForList(
                "SELECT name FROM inv_product WHERE tenant_id = ? AND id = ?"
                        + " AND deleted_at IS NULL",
                String.class, TenantContext.tenantId(), productId);
        if (names.isEmpty()) {
            throw BizException.notFound("商品不存在: " + productId);
        }
        return names.get(0);
    }

    private long requiredLong(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.asText().isBlank()) {
            throw BizException.badRequest("事件缺少字段: " + field);
        }
        try {
            return Long.parseLong(value.asText());
        } catch (NumberFormatException ex) {
            throw BizException.badRequest("事件字段不是数字: " + field);
        }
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
}
