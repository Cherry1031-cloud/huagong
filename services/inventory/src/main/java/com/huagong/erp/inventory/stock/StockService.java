package com.huagong.erp.inventory.stock;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.inventory.InventoryDtos;
import com.huagong.erp.inventory.InventoryEvents;
import com.huagong.erp.inventory.InventoryQuery;
import com.huagong.erp.inventory.master.MasterDataService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class StockService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final InventoryEvents events;
    private final MasterDataService master;

    public StockService(JdbcTemplate jdbc, IdGenerator ids, InventoryEvents events,
                        MasterDataService master) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.events = events;
        this.master = master;
    }

    public PageResult<InventoryDtos.StockInView> pageIn(InventoryQuery query) {
        return page("inv_stock_in", query, this::viewIn);
    }

    public PageResult<InventoryDtos.StockOutView> pageOut(InventoryQuery query) {
        return page("inv_stock_out", query, this::viewOut);
    }

    public InventoryDtos.StockInView viewIn(long id) {
        InRecord record = requireIn(id);
        return new InventoryDtos.StockInView(String.valueOf(id), record.code(),
                String.valueOf(record.warehouseId()), record.bizDate(), record.status(),
                record.totalQuantity(), record.totalAmount(), record.remark(),
                record.createdAt(), inItems(id));
    }

    public InventoryDtos.StockOutView viewOut(long id) {
        OutRecord record = requireOut(id);
        return new InventoryDtos.StockOutView(String.valueOf(id), record.code(),
                String.valueOf(record.warehouseId()), record.bizDate(), record.status(),
                record.totalQuantity(), record.totalAmount(), record.remark(),
                record.createdAt(), outItems(id));
    }

    @Transactional
    public long createIn(InventoryDtos.StockInRequest request) {
        master.requireWarehouse(request.warehouseId());
        long id = ids.next();
        Totals totals = totals(request.items());
        jdbc.update("""
                INSERT INTO inv_stock_in
                    (id, tenant_id, code, warehouse_id, biz_date, status, total_quantity,
                     total_amount, remark)
                VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, id, TenantContext.tenantId(), "RK" + id, request.warehouseId(),
                request.bizDate(), totals.quantity(), totals.amount(), request.remark());
        writeInItems(id, request.items());
        events.emit("STOCK_IN", id, "stock_in.created", Map.of(
                "id", String.valueOf(id), "code", "RK" + id));
        return id;
    }

    @Transactional
    public void updateIn(long id, InventoryDtos.StockInRequest request) {
        InRecord record = requireIn(id);
        requireDraft(record.status());
        master.requireWarehouse(request.warehouseId());
        Totals totals = totals(request.items());
        jdbc.update("""
                UPDATE inv_stock_in SET warehouse_id = ?, biz_date = ?, total_quantity = ?,
                    total_amount = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.warehouseId(), request.bizDate(), totals.quantity(),
                totals.amount(), request.remark(), id, TenantContext.tenantId());
        jdbc.update("DELETE FROM inv_stock_in_item WHERE tenant_id = ? AND stock_in_id = ?",
                TenantContext.tenantId(), id);
        writeInItems(id, request.items());
    }

    @Transactional
    public void deleteIn(long id) {
        requireDraft(requireIn(id).status());
        jdbc.update("""
                UPDATE inv_stock_in SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        jdbc.update("DELETE FROM inv_stock_in_item WHERE tenant_id = ? AND stock_in_id = ?",
                TenantContext.tenantId(), id);
    }

    @Transactional
    public void confirmIn(long id) {
        InRecord record = requireIn(id);
        requireDraft(record.status());
        for (var item : inItems(id)) {
            long productId = Long.parseLong(item.productId());
            BigDecimal before = lockInventory(productId, record.warehouseId());
            BigDecimal after = before.add(item.quantity());
            setInventory(productId, record.warehouseId(), after);
            insertTransaction(item, record, "STOCK_IN", record.code(), "IN", before, after);
            if (StringUtils.hasText(item.batchNo())) {
                adjustBatch(productId, record.warehouseId(), item.batchNo(),
                        item.productionDate(), item.expiryDate(), item.quantity());
            }
        }
        jdbc.update("""
                UPDATE inv_stock_in SET status = 'CONFIRMED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        events.emit("STOCK_IN", id, "stock_in.confirmed", Map.of(
                "id", String.valueOf(id), "code", record.code(),
                "warehouseId", String.valueOf(record.warehouseId()),
                "totalQuantity", record.totalQuantity()));
    }

    @Transactional
    public long createOut(InventoryDtos.StockOutRequest request) {
        master.requireWarehouse(request.warehouseId());
        long id = ids.next();
        Totals totals = totals(request.items());
        jdbc.update("""
                INSERT INTO inv_stock_out
                    (id, tenant_id, code, warehouse_id, biz_date, status, total_quantity,
                     total_amount, remark)
                VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, id, TenantContext.tenantId(), "CK" + id, request.warehouseId(),
                request.bizDate(), totals.quantity(), totals.amount(), request.remark());
        writeOutItems(id, request.items());
        events.emit("STOCK_OUT", id, "stock_out.created", Map.of(
                "id", String.valueOf(id), "code", "CK" + id));
        return id;
    }

    @Transactional
    public void updateOut(long id, InventoryDtos.StockOutRequest request) {
        OutRecord record = requireOut(id);
        requireDraft(record.status());
        master.requireWarehouse(request.warehouseId());
        Totals totals = totals(request.items());
        jdbc.update("""
                UPDATE inv_stock_out SET warehouse_id = ?, biz_date = ?, total_quantity = ?,
                    total_amount = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.warehouseId(), request.bizDate(), totals.quantity(),
                totals.amount(), request.remark(), id, TenantContext.tenantId());
        jdbc.update("DELETE FROM inv_stock_out_item WHERE tenant_id = ? AND stock_out_id = ?",
                TenantContext.tenantId(), id);
        writeOutItems(id, request.items());
    }

    @Transactional
    public void deleteOut(long id) {
        requireDraft(requireOut(id).status());
        jdbc.update("""
                UPDATE inv_stock_out SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        jdbc.update("DELETE FROM inv_stock_out_item WHERE tenant_id = ? AND stock_out_id = ?",
                TenantContext.tenantId(), id);
    }

    @Transactional
    public void confirmOut(long id) {
        OutRecord record = requireOut(id);
        requireDraft(record.status());
        List<InventoryDtos.StockItemView> lines = outItems(id);
        for (var item : lines) {
            long productId = Long.parseLong(item.productId());
            BigDecimal before = lockInventory(productId, record.warehouseId());
            if (before.compareTo(item.quantity()) < 0) {
                throw BizException.conflict("库存不足: " + item.productName());
            }
            BigDecimal after = before.subtract(item.quantity());
            setInventory(productId, record.warehouseId(), after);
            insertTransactionOut(item, record, "STOCK_OUT", record.code(), "OUT", before, after);
            if (StringUtils.hasText(item.batchNo())) {
                adjustBatch(productId, record.warehouseId(), item.batchNo(),
                        null, null, item.quantity().negate());
            }
        }
        jdbc.update("""
                UPDATE inv_stock_out SET status = 'CONFIRMED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        events.emit("STOCK_OUT", id, "stock_out.confirmed", Map.of(
                "id", String.valueOf(id), "code", record.code(),
                "warehouseId", String.valueOf(record.warehouseId()),
                "totalQuantity", record.totalQuantity()));
    }

    private void writeInItems(long documentId, List<InventoryDtos.StockItemRequest> items) {
        for (var item : items) {
            BigDecimal amount = nz(item.quantity()).multiply(nz(item.unitPrice()));
            jdbc.update("""
                    INSERT INTO inv_stock_in_item
                        (id, tenant_id, stock_in_id, product_id, product_name, batch_no,
                         production_date, expiry_date, unit, quantity, unit_price, amount, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), documentId, item.productId(),
                    item.productName(), item.batchNo(), item.productionDate(), item.expiryDate(),
                    item.unit(), nz(item.quantity()), nz(item.unitPrice()), amount,
                    item.remark());
        }
    }

    private void writeOutItems(long documentId, List<InventoryDtos.StockItemRequest> items) {
        for (var item : items) {
            BigDecimal amount = nz(item.quantity()).multiply(nz(item.unitPrice()));
            jdbc.update("""
                    INSERT INTO inv_stock_out_item
                        (id, tenant_id, stock_out_id, product_id, product_name, batch_no, unit,
                         quantity, unit_price, amount, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), documentId, item.productId(),
                    item.productName(), item.batchNo(), item.unit(), nz(item.quantity()),
                    nz(item.unitPrice()), amount, item.remark());
        }
    }

    private List<InventoryDtos.StockItemView> inItems(long documentId) {
        return jdbc.query("""
                SELECT * FROM inv_stock_in_item
                WHERE tenant_id = ? AND stock_in_id = ? AND deleted_at IS NULL ORDER BY id
                """, (rs, rowNum) -> new InventoryDtos.StockItemView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getString("batch_no"),
                rs.getObject("production_date", LocalDate.class),
                rs.getObject("expiry_date", LocalDate.class), rs.getString("unit"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("amount"), rs.getString("remark")),
                TenantContext.tenantId(), documentId);
    }

    private List<InventoryDtos.StockItemView> outItems(long documentId) {
        return jdbc.query("""
                SELECT * FROM inv_stock_out_item
                WHERE tenant_id = ? AND stock_out_id = ? AND deleted_at IS NULL ORDER BY id
                """, (rs, rowNum) -> new InventoryDtos.StockItemView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getString("batch_no"), null, null,
                rs.getString("unit"), rs.getBigDecimal("quantity"),
                rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"),
                rs.getString("remark")), TenantContext.tenantId(), documentId);
    }

    private BigDecimal lockInventory(long productId, long warehouseId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, quantity FROM inv_inventory
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ? FOR UPDATE
                """, TenantContext.tenantId(), productId, warehouseId);
        if (rows.isEmpty()) {
            jdbc.update("""
                    INSERT INTO inv_inventory (id, tenant_id, product_id, warehouse_id, quantity)
                    VALUES (?, ?, ?, ?, 0)
                    """, ids.next(), TenantContext.tenantId(), productId, warehouseId);
            return BigDecimal.ZERO;
        }
        return (BigDecimal) rows.get(0).get("quantity");
    }

    private void setInventory(long productId, long warehouseId, BigDecimal quantity) {
        jdbc.update("""
                UPDATE inv_inventory SET quantity = ?, updated_at = NOW(3)
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ?
                """, quantity, TenantContext.tenantId(), productId, warehouseId);
    }

    private void adjustBatch(long productId, long warehouseId, String batchNo,
                             LocalDate productionDate, LocalDate expiryDate, BigDecimal delta) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, quantity FROM inv_stock_batch
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ? AND batch_no = ?
                FOR UPDATE
                """, TenantContext.tenantId(), productId, warehouseId, batchNo);
        if (rows.isEmpty()) {
            if (delta.signum() < 0) {
                throw BizException.conflict("批次库存不足: " + batchNo);
            }
            jdbc.update("""
                    INSERT INTO inv_stock_batch
                        (id, tenant_id, product_id, warehouse_id, batch_no, production_date,
                         expiry_date, quantity)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), productId, warehouseId, batchNo,
                    productionDate, expiryDate, delta);
            return;
        }
        BigDecimal before = (BigDecimal) rows.get(0).get("quantity");
        BigDecimal after = before.add(delta);
        if (after.signum() < 0) {
            throw BizException.conflict("批次库存不足: " + batchNo);
        }
        jdbc.update("""
                UPDATE inv_stock_batch SET quantity = ?,
                    production_date = COALESCE(?, production_date),
                    expiry_date = COALESCE(?, expiry_date), updated_at = NOW(3)
                WHERE id = ?
                """, after, productionDate, expiryDate, rows.get(0).get("id"));
    }

    private void insertTransaction(InventoryDtos.StockItemView item, InRecord record,
                                   String bizType, String bizNo, String direction,
                                   BigDecimal before, BigDecimal after) {
        jdbc.update("""
                INSERT INTO inv_inventory_transaction
                    (id, tenant_id, product_id, warehouse_id, biz_type, biz_id, biz_no,
                     batch_no, expiry_date, direction, quantity, before_qty, after_qty,
                     unit_price)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ids.next(), TenantContext.tenantId(), Long.valueOf(item.productId()),
                record.warehouseId(), bizType, record.id(), bizNo, item.batchNo(),
                item.expiryDate(), direction, item.quantity(), before, after,
                item.unitPrice());
    }

    private void insertTransactionOut(InventoryDtos.StockItemView item, OutRecord record,
                                      String bizType, String bizNo, String direction,
                                      BigDecimal before, BigDecimal after) {
        jdbc.update("""
                INSERT INTO inv_inventory_transaction
                    (id, tenant_id, product_id, warehouse_id, biz_type, biz_id, biz_no,
                     batch_no, direction, quantity, before_qty, after_qty, unit_price)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ids.next(), TenantContext.tenantId(), Long.valueOf(item.productId()),
                record.warehouseId(), bizType, record.id(), bizNo, item.batchNo(), direction,
                item.quantity(), before, after, item.unitPrice());
    }

    private InRecord requireIn(long id) {
        List<InRecord> rows = jdbc.query("""
                SELECT * FROM inv_stock_in WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new InRecord(rs.getLong("id"), rs.getString("code"),
                rs.getLong("warehouse_id"), rs.getObject("biz_date", LocalDate.class),
                rs.getString("status"), rs.getBigDecimal("total_quantity"),
                rs.getBigDecimal("total_amount"), rs.getString("remark"),
                rs.getObject("created_at", LocalDateTime.class)), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("入库单不存在");
        }
        return rows.get(0);
    }

    private OutRecord requireOut(long id) {
        List<OutRecord> rows = jdbc.query("""
                SELECT * FROM inv_stock_out WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new OutRecord(rs.getLong("id"), rs.getString("code"),
                rs.getLong("warehouse_id"), rs.getObject("biz_date", LocalDate.class),
                rs.getString("status"), rs.getBigDecimal("total_quantity"),
                rs.getBigDecimal("total_amount"), rs.getString("remark"),
                rs.getObject("created_at", LocalDateTime.class)), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("出库单不存在");
        }
        return rows.get(0);
    }

    private static void requireDraft(String status) {
        if (!"DRAFT".equals(status)) {
            throw BizException.conflict("只有草稿单据可以操作");
        }
    }

    private static Totals totals(List<?> items) {
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal amount = BigDecimal.ZERO;
        for (Object raw : items) {
            if (raw instanceof InventoryDtos.StockItemRequest item) {
                BigDecimal qty = nz(item.quantity());
                quantity = quantity.add(qty);
                amount = amount.add(qty.multiply(nz(item.unitPrice())));
            }
        }
        return new Totals(quantity, amount);
    }

    private <T> PageResult<T> page(String table, InventoryQuery query,
                                   java.util.function.Function<Long, T> view) {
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
        if (query.getWarehouseId() != null) {
            where.append(" AND warehouse_id = :warehouseId");
            params.addValue("warehouseId", query.getWarehouseId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM " + table + where,
                params, Long.class);
        List<T> records = named.query("SELECT id FROM " + table + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> view.apply(rs.getLong("id")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private record Totals(BigDecimal quantity, BigDecimal amount) {
    }

    private record InRecord(long id, String code, long warehouseId, LocalDate bizDate,
                            String status, BigDecimal totalQuantity, BigDecimal totalAmount,
                            String remark, LocalDateTime createdAt) {
    }

    private record OutRecord(long id, String code, long warehouseId, LocalDate bizDate,
                             String status, BigDecimal totalQuantity, BigDecimal totalAmount,
                             String remark, LocalDateTime createdAt) {
    }
}
