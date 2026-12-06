package com.huagong.erp.purchase;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class PurchaseService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;

    public PurchaseService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                           ObjectMapper json) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
    }

    public PageResult<PurchaseDtos.SupplierView> suppliers(PurchaseQuery query) {
        MapSqlParameterSource params = params(query);
        String where = where(query, true, true);
        Long total = named.queryForObject("SELECT COUNT(*) FROM pur_supplier" + where,
                params, Long.class);
        List<PurchaseDtos.SupplierView> records = named.query("SELECT * FROM pur_supplier"
                        + where + " ORDER BY id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new PurchaseDtos.SupplierView(
                        String.valueOf(rs.getLong("id")), rs.getString("code"),
                        rs.getString("name"), rs.getString("contact"), rs.getString("phone"),
                        rs.getString("email"), rs.getString("address"), rs.getInt("status"),
                        rs.getString("remark")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createSupplier(PurchaseDtos.SupplierRequest request) {
        long id = ids.next();
        String code = StringUtils.hasText(request.code()) ? request.code() : "GYS" + id;
        jdbc.update("""
                INSERT INTO pur_supplier
                    (id, tenant_id, code, name, contact, phone, email, address, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), code, request.name(), request.contact(),
                request.phone(), request.email(), request.address(),
                request.status() == null ? 1 : request.status(), request.remark());
        event("SUPPLIER", id, "supplier.created", Map.of(
                "id", String.valueOf(id), "code", code));
        return id;
    }

    @Transactional
    public void updateSupplier(long id, PurchaseDtos.SupplierRequest request) {
        requireSupplier(id);
        int updated = jdbc.update("""
                UPDATE pur_supplier SET code = COALESCE(?, code), name = ?, contact = ?,
                    phone = ?, email = ?, address = ?, status = ?, remark = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, StringUtils.hasText(request.code()) ? request.code() : null,
                request.name(), request.contact(), request.phone(), request.email(),
                request.address(), request.status() == null ? 1 : request.status(),
                request.remark(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("供应商不存在");
        }
    }

    @Transactional
    public void deleteSupplier(long id) {
        requireSupplier(id);
        jdbc.update("""
                UPDATE pur_supplier SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    public PageResult<PurchaseDtos.OrderView> orders(PurchaseQuery query) {
        MapSqlParameterSource params = params(query);
        String where = where(query, true, false);
        Long total = named.queryForObject("SELECT COUNT(*) FROM pur_order" + where,
                params, Long.class);
        List<PurchaseDtos.OrderView> records = named.query("SELECT id FROM pur_order" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> viewOrder(rs.getLong("id")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public PurchaseDtos.OrderView viewOrder(long id) {
        OrderRecord r = requireOrder(id);
        return new PurchaseDtos.OrderView(String.valueOf(id), r.code(), nullableId(r.companyId()),
                String.valueOf(r.supplierId()), r.orderDate(), r.expectedDate(), r.status(),
                r.totalQuantity(), r.totalAmount(), nullableId(r.stockInId()), r.stockInCode(),
                r.remark(), r.createdAt(), orderItems(id));
    }

    @Transactional
    public long createOrder(PurchaseDtos.OrderRequest request, Long companyId) {
        requireSupplier(request.supplierId());
        long id = ids.next();
        Totals totals = totals(request.items());
        jdbc.update("""
                INSERT INTO pur_order
                    (id, tenant_id, company_id, code, supplier_id, order_date, expected_date,
                     status, total_quantity, total_amount, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, id, TenantContext.tenantId(), companyId, "CG" + id, request.supplierId(),
                request.orderDate(), request.expectedDate(), totals.quantity(), totals.amount(),
                request.remark());
        writeOrderItems(id, request.items());
        event("PURCHASE_ORDER", id, "purchase_order.created", Map.of(
                "id", String.valueOf(id), "code", "CG" + id));
        return id;
    }

    @Transactional
    public void updateOrder(long id, PurchaseDtos.OrderRequest request) {
        OrderRecord r = requireOrder(id);
        requireDraft(r.status());
        requireSupplier(request.supplierId());
        Totals totals = totals(request.items());
        jdbc.update("""
                UPDATE pur_order SET supplier_id = ?, order_date = ?, expected_date = ?,
                    total_quantity = ?, total_amount = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.supplierId(), request.orderDate(), request.expectedDate(),
                totals.quantity(), totals.amount(), request.remark(), id,
                TenantContext.tenantId());
        jdbc.update("DELETE FROM pur_order_item WHERE tenant_id = ? AND order_id = ?",
                TenantContext.tenantId(), id);
        writeOrderItems(id, request.items());
    }

    @Transactional
    public void deleteOrder(long id) {
        requireDraft(requireOrder(id).status());
        jdbc.update("""
                UPDATE pur_order SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        jdbc.update("DELETE FROM pur_order_item WHERE tenant_id = ? AND order_id = ?",
                TenantContext.tenantId(), id);
    }

    @Transactional
    public void confirmOrder(long id) {
        OrderRecord r = requireOrder(id);
        requireDraft(r.status());
        jdbc.update("""
                UPDATE pur_order SET status = 'CONFIRMED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        event("PURCHASE_ORDER", id, "purchase_order.confirmed", Map.of(
                "id", String.valueOf(id), "code", r.code(),
                "supplierId", String.valueOf(r.supplierId()),
                "totalAmount", r.totalAmount()));
    }

    /**
     * Records receipts only. inventory-service consumes the emitted event to
     * create the stock-in; purchase never writes inventory tables.
     */
    @Transactional
    public void receive(long id, PurchaseDtos.ReceiveRequest request) {
        OrderRecord order = requireOrder(id);
        if (!"CONFIRMED".equals(order.status()) && !"PARTIAL".equals(order.status())) {
            throw BizException.conflict("只有已确认的采购订单可以到货");
        }
        List<PurchaseDtos.ItemView> items = orderItems(id);
        List<PurchaseDtos.ReceiveLine> lines = request.lines() == null || request.lines().isEmpty()
                ? items.stream().map(item -> new PurchaseDtos.ReceiveLine(
                        Long.valueOf(item.id()), item.quantity().subtract(item.receivedQuantity())))
                .filter(line -> line.quantity().signum() > 0).toList()
                : request.lines();
        List<Map<String, Object>> received = new ArrayList<>();
        for (PurchaseDtos.ReceiveLine line : lines) {
            PurchaseDtos.ItemView item = items.stream()
                    .filter(candidate -> candidate.id().equals(String.valueOf(line.itemId())))
                    .findFirst()
                    .orElseThrow(() -> BizException.notFound("采购明细不存在"));
            BigDecimal remaining = item.quantity().subtract(item.receivedQuantity());
            if (line.quantity().signum() <= 0 || line.quantity().compareTo(remaining) > 0) {
                throw BizException.conflict("到货数量超出未到货数量: " + item.productName());
            }
            jdbc.update("""
                    UPDATE pur_order_item SET received_quantity = received_quantity + ?,
                        updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                    """, line.quantity(), line.itemId(), TenantContext.tenantId());
            received.add(Map.of(
                    "productId", item.productId(),
                    "productName", item.productName(),
                    "quantity", line.quantity(),
                    "unitPrice", item.unitPrice()));
        }
        List<PurchaseDtos.ItemView> after = orderItems(id);
        boolean allReceived = after.stream()
                .allMatch(item -> item.receivedQuantity().compareTo(item.quantity()) >= 0);
        jdbc.update("""
                UPDATE pur_order SET status = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, allReceived ? "RECEIVED" : "PARTIAL", id, TenantContext.tenantId());
        event("PURCHASE_ORDER", id, "purchase_order.received", Map.of(
                "id", String.valueOf(id), "code", order.code(),
                "supplierId", String.valueOf(order.supplierId()),
                "supplierName", supplierName(order.supplierId()),
                "warehouseId", String.valueOf(request.warehouseId()),
                "lines", received));
    }

    public PageResult<PurchaseDtos.ReturnView> returns(PurchaseQuery query) {
        MapSqlParameterSource params = params(query);
        String where = where(query, true, false);
        Long total = named.queryForObject("SELECT COUNT(*) FROM pur_return" + where,
                params, Long.class);
        List<PurchaseDtos.ReturnView> records = named.query("SELECT id FROM pur_return" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> viewReturn(rs.getLong("id")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public PurchaseDtos.ReturnView viewReturn(long id) {
        ReturnRecord r = requireReturn(id);
        return new PurchaseDtos.ReturnView(String.valueOf(id), r.code(),
                String.valueOf(r.supplierId()), nullableId(r.purchaseOrderId()),
                String.valueOf(r.warehouseId()), r.returnDate(), r.status(), r.totalQuantity(),
                r.totalAmount(), r.remark(), r.createdAt(), returnItems(id));
    }

    @Transactional
    public long createReturn(PurchaseDtos.ReturnRequest request) {
        requireSupplier(request.supplierId());
        long id = ids.next();
        Totals totals = totals(request.items());
        jdbc.update("""
                INSERT INTO pur_return
                    (id, tenant_id, code, supplier_id, purchase_order_id, warehouse_id,
                     return_date, status, total_quantity, total_amount, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, id, TenantContext.tenantId(), "CT" + id, request.supplierId(),
                request.purchaseOrderId(), request.warehouseId(), request.returnDate(),
                totals.quantity(), totals.amount(), request.remark());
        writeReturnItems(id, request.items());
        event("PURCHASE_RETURN", id, "purchase_return.created", Map.of(
                "id", String.valueOf(id), "code", "CT" + id));
        return id;
    }

    @Transactional
    public void confirmReturn(long id) {
        ReturnRecord r = requireReturn(id);
        requireDraft(r.status());
        jdbc.update("""
                UPDATE pur_return SET status = 'CONFIRMED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        List<Map<String, Object>> lines = new ArrayList<>();
        for (PurchaseDtos.ItemView item : returnItems(id)) {
            lines.add(Map.of("productId", item.productId(), "quantity", item.quantity(),
                    "unitPrice", item.unitPrice()));
        }
        event("PURCHASE_RETURN", id, "purchase_return.confirmed", Map.of(
                "id", String.valueOf(id), "code", r.code(),
                "supplierId", String.valueOf(r.supplierId()),
                "warehouseId", String.valueOf(r.warehouseId()),
                "totalAmount", r.totalAmount(), "lines", lines));
    }

    private void writeOrderItems(long orderId, List<PurchaseDtos.ItemRequest> items) {
        for (var item : items) {
            BigDecimal amount = item.quantity().multiply(nz(item.unitPrice()));
            jdbc.update("""
                    INSERT INTO pur_order_item
                        (id, tenant_id, order_id, product_id, product_name, unit, quantity,
                         received_quantity, unit_price, amount, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), orderId, item.productId(),
                    item.productName(), item.unit(), item.quantity(), nz(item.unitPrice()),
                    amount, item.remark());
        }
    }

    private List<PurchaseDtos.ItemView> orderItems(long orderId) {
        return jdbc.query("""
                SELECT * FROM pur_order_item
                WHERE tenant_id = ? AND order_id = ? AND deleted_at IS NULL ORDER BY id
                """, (rs, rowNum) -> new PurchaseDtos.ItemView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getString("unit"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("received_quantity"),
                rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"),
                rs.getString("remark")), TenantContext.tenantId(), orderId);
    }

    private void writeReturnItems(long returnId, List<PurchaseDtos.ItemRequest> items) {
        for (var item : items) {
            BigDecimal amount = item.quantity().multiply(nz(item.unitPrice()));
            jdbc.update("""
                    INSERT INTO pur_return_item
                        (id, tenant_id, return_id, product_id, product_name, unit, quantity,
                         unit_price, amount, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), returnId, item.productId(),
                    item.productName(), item.unit(), item.quantity(), nz(item.unitPrice()),
                    amount, item.remark());
        }
    }

    private List<PurchaseDtos.ItemView> returnItems(long returnId) {
        return jdbc.query("""
                SELECT * FROM pur_return_item
                WHERE tenant_id = ? AND return_id = ? AND deleted_at IS NULL ORDER BY id
                """, (rs, rowNum) -> new PurchaseDtos.ItemView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getString("unit"),
                rs.getBigDecimal("quantity"), BigDecimal.ZERO, rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("amount"), rs.getString("remark")),
                TenantContext.tenantId(), returnId);
    }

    private OrderRecord requireOrder(long id) {
        List<OrderRecord> rows = jdbc.query("""
                SELECT * FROM pur_order WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new OrderRecord(rs.getLong("id"),
                rs.getObject("company_id", Long.class), rs.getString("code"),
                rs.getLong("supplier_id"), rs.getObject("order_date", LocalDate.class),
                rs.getObject("expected_date", LocalDate.class), rs.getString("status"),
                rs.getBigDecimal("total_quantity"), rs.getBigDecimal("total_amount"),
                rs.getObject("stock_in_id", Long.class), rs.getString("stock_in_code"),
                rs.getString("remark"), rs.getObject("created_at", LocalDateTime.class)),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("采购订单不存在");
        }
        return rows.get(0);
    }

    private ReturnRecord requireReturn(long id) {
        List<ReturnRecord> rows = jdbc.query("""
                SELECT * FROM pur_return WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new ReturnRecord(rs.getLong("id"), rs.getString("code"),
                rs.getLong("supplier_id"), rs.getObject("purchase_order_id", Long.class),
                rs.getLong("warehouse_id"), rs.getObject("return_date", LocalDate.class),
                rs.getString("status"), rs.getBigDecimal("total_quantity"),
                rs.getBigDecimal("total_amount"), rs.getString("remark"),
                rs.getObject("created_at", LocalDateTime.class)), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("采购退货单不存在");
        }
        return rows.get(0);
    }

    private void requireSupplier(long id) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pur_supplier
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, Integer.class, id, TenantContext.tenantId());
        if (count == null || count == 0) {
            throw BizException.notFound("供应商不存在");
        }
    }

    private static void requireDraft(String status) {
        if (!"DRAFT".equals(status)) {
            throw BizException.conflict("只有草稿单据可以操作");
        }
    }

    private static Totals totals(List<PurchaseDtos.ItemRequest> items) {
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal amount = BigDecimal.ZERO;
        for (var item : items) {
            quantity = quantity.add(item.quantity());
            amount = amount.add(item.quantity().multiply(nz(item.unitPrice())));
        }
        return new Totals(quantity, amount);
    }

    private MapSqlParameterSource params(PurchaseQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        if (StringUtils.hasText(query.getKeyword())) {
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            params.addValue("status", query.getStatus());
        }
        if (query.getSupplierId() != null) {
            params.addValue("supplierId", query.getSupplierId());
        }
        return params;
    }

    private String where(PurchaseQuery query, boolean withStatus, boolean withName) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(withName
                    ? " AND (name LIKE :keyword OR code LIKE :keyword)"
                    : " AND code LIKE :keyword");
        }
        if (withStatus && StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
        }
        if (query.getSupplierId() != null) {
            where.append(" AND supplier_id = :supplierId");
        }
        return where.toString();
    }

    private void event(String aggregateType, long id, String eventType, Map<?, ?> payload) {
        outbox.append(aggregateType, String.valueOf(id), eventType,
                json.writeValueAsString(payload));
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String supplierName(long supplierId) {
        List<String> names = jdbc.queryForList(
                "SELECT name FROM pur_supplier WHERE tenant_id = ? AND id = ?"
                        + " AND deleted_at IS NULL",
                String.class, TenantContext.tenantId(), supplierId);
        return names.isEmpty() ? "供应商" + supplierId : names.get(0);
    }

    private static String nullableId(Long value) {
        return value == null ? null : String.valueOf(value);
    }

    private record Totals(BigDecimal quantity, BigDecimal amount) {
    }

    private record OrderRecord(long id, Long companyId, String code, long supplierId,
                               LocalDate orderDate, LocalDate expectedDate, String status,
                               BigDecimal totalQuantity, BigDecimal totalAmount,
                               Long stockInId, String stockInCode, String remark,
                               LocalDateTime createdAt) {
    }

    private record ReturnRecord(long id, String code, long supplierId, Long purchaseOrderId,
                                long warehouseId, LocalDate returnDate, String status,
                                BigDecimal totalQuantity, BigDecimal totalAmount, String remark,
                                LocalDateTime createdAt) {
    }
}
