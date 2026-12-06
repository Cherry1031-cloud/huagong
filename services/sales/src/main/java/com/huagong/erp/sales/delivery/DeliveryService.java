package com.huagong.erp.sales.delivery;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.sales.DocumentQuery;
import com.huagong.erp.sales.SalesDtos;
import com.huagong.erp.sales.SalesEvents;
import com.huagong.erp.sales.document.ItemMath;
import com.huagong.erp.sales.document.LineItemRequest;
import com.huagong.erp.sales.document.LineItemView;
import com.huagong.erp.sales.document.SalesItemRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class DeliveryService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final SalesItemRepository items;
    private final SalesEvents events;

    public DeliveryService(JdbcTemplate jdbc, IdGenerator ids, SalesItemRepository items,
                           SalesEvents events) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.items = items;
        this.events = events;
    }

    public PageResult<SalesDtos.DeliveryView> page(DocumentQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND code LIKE :keyword");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.getContractId() != null) {
            where.append(" AND contract_id = :contractId");
            params.addValue("contractId", query.getContractId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM sal_delivery" + where,
                params, Long.class);
        List<SalesDtos.DeliveryView> records = named.query(
                "SELECT * FROM sal_delivery" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> view(rs.getLong("id"), map(rs)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public SalesDtos.DeliveryView view(long id) {
        return view(id, require(id));
    }

    @Transactional
    public long create(SalesDtos.DeliveryRequest request) {
        requireContract(request.contractId());
        Totals totals = totals(request.items());
        long id = ids.next();
        jdbc.update("""
                INSERT INTO sal_delivery
                    (id, tenant_id, code, contract_id, warehouse_id, delivery_date, status,
                     total_quantity, total_amount, total_cost, remark)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), "XC" + id, request.contractId(),
                request.warehouseId(), request.deliveryDate(), totals.quantity(),
                totals.amount(), totals.cost(), request.remark());
        items.writeDeliveryItems(TenantContext.tenantId(), id, request.items());
        events.emit("DELIVERY", id, "delivery.created", Map.of(
                "id", String.valueOf(id), "code", "XC" + id,
                "contractId", String.valueOf(request.contractId())));
        return id;
    }

    @Transactional
    public void update(long id, SalesDtos.DeliveryRequest request) {
        DeliveryRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿出库单可以修改");
        }
        requireContract(request.contractId());
        Totals totals = totals(request.items());
        jdbc.update("""
                UPDATE sal_delivery SET contract_id = ?, warehouse_id = ?, delivery_date = ?,
                    total_quantity = ?, total_amount = ?, total_cost = ?, remark = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.contractId(), request.warehouseId(), request.deliveryDate(),
                totals.quantity(), totals.amount(), totals.cost(), request.remark(), id,
                TenantContext.tenantId());
        items.deleteDeliveryItems(TenantContext.tenantId(), id);
        items.writeDeliveryItems(TenantContext.tenantId(), id, request.items());
        events.emit("DELIVERY", id, "delivery.updated", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void delete(long id) {
        DeliveryRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿出库单可以删除");
        }
        jdbc.update("""
                UPDATE sal_delivery SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        items.deleteDeliveryItems(TenantContext.tenantId(), id);
        events.emit("DELIVERY", id, "delivery.deleted", Map.of("id", String.valueOf(id)));
    }

    /**
     * Emits the stock movement event. inventory-service owns stock deduction;
     * this service never writes inventory tables.
     */
    @Transactional
    public void confirm(long id) {
        DeliveryRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿出库单可以确认");
        }
        jdbc.update("""
                UPDATE sal_delivery SET status = 'CONFIRMED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        List<Map<String, Object>> lines = new ArrayList<>();
        for (LineItemView item : items.deliveryItems(TenantContext.tenantId(), id)) {
            lines.add(Map.of(
                    "contractItemId", item.contractItemId(),
                    "productId", item.productId() == null ? "" : item.productId(),
                    "quantity", item.quantity(),
                    "costAmount", item.costAmount()));
        }
        Long customerId = jdbc.queryForObject("""
                SELECT customer_id FROM sal_contract
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, Long.class, TenantContext.tenantId(), record.contractId());
        events.emit("DELIVERY", id, "delivery.confirmed", Map.of(
                "id", String.valueOf(id), "code", record.code(),
                "contractId", String.valueOf(record.contractId()),
                "customerId", String.valueOf(customerId),
                "warehouseId", String.valueOf(record.warehouseId()),
                "totalAmount", record.totalAmount(),
                "totalCost", record.totalCost(),
                "lines", lines));
    }

    private void requireContract(long contractId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sal_contract
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, Integer.class, contractId, TenantContext.tenantId());
        if (count == null || count == 0) {
            throw BizException.notFound("合同不存在");
        }
    }

    private static Totals totals(List<LineItemRequest> lines) {
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal amount = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        for (LineItemRequest line : lines) {
            BigDecimal qty = ItemMath.nz(line.quantity());
            quantity = quantity.add(qty);
            amount = amount.add(qty.multiply(ItemMath.nz(line.unitPrice())));
            cost = cost.add(qty.multiply(ItemMath.nz(line.costPrice())));
        }
        return new Totals(quantity, amount, cost);
    }

    private SalesDtos.DeliveryView view(long id, DeliveryRecord r) {
        return new SalesDtos.DeliveryView(String.valueOf(id), r.code(),
                String.valueOf(r.contractId()), String.valueOf(r.warehouseId()),
                r.deliveryDate(), r.status(), r.totalQuantity(), r.totalAmount(),
                r.totalCost(), r.remark(), r.createdAt(),
                items.deliveryItems(TenantContext.tenantId(), id));
    }

    private DeliveryRecord require(long id) {
        List<DeliveryRecord> rows = jdbc.query("""
                SELECT * FROM sal_delivery
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> map(rs), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("出库单不存在");
        }
        return rows.get(0);
    }

    private static DeliveryRecord map(java.sql.ResultSet rs) {
        try {
            return new DeliveryRecord(rs.getLong("id"), rs.getString("code"),
                    rs.getLong("contract_id"), rs.getLong("warehouse_id"),
                    rs.getObject("delivery_date", LocalDate.class), rs.getString("status"),
                    rs.getBigDecimal("total_quantity"), rs.getBigDecimal("total_amount"),
                    rs.getBigDecimal("total_cost"), rs.getString("remark"),
                    rs.getObject("created_at", LocalDateTime.class));
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private record Totals(BigDecimal quantity, BigDecimal amount, BigDecimal cost) {
    }

    private record DeliveryRecord(
            long id, String code, long contractId, long warehouseId, LocalDate deliveryDate,
            String status, BigDecimal totalQuantity, BigDecimal totalAmount,
            BigDecimal totalCost, String remark, LocalDateTime createdAt
    ) {
    }
}
