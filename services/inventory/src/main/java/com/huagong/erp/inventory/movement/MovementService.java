package com.huagong.erp.inventory.movement;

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
public class MovementService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final InventoryEvents events;
    private final MasterDataService master;

    public MovementService(JdbcTemplate jdbc, IdGenerator ids, InventoryEvents events,
                           MasterDataService master) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.events = events;
        this.master = master;
    }

    public PageResult<InventoryDtos.TransferView> pageTransfers(InventoryQuery query) {
        MapSqlParameterSource params = baseParams(query);
        String where = baseWhere(query);
        Long total = named.queryForObject("SELECT COUNT(*) FROM inv_transfer" + where,
                params, Long.class);
        List<InventoryDtos.TransferView> records = named.query(
                "SELECT id FROM inv_transfer" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> viewTransfer(rs.getLong("id")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public InventoryDtos.TransferView viewTransfer(long id) {
        TransferRecord r = requireTransfer(id);
        return new InventoryDtos.TransferView(String.valueOf(id), r.code(),
                String.valueOf(r.fromWarehouseId()), String.valueOf(r.toWarehouseId()),
                r.bizDate(), r.status(), r.totalQuantity(), r.totalAmount(), r.remark(),
                r.createdAt(), transferItems(id));
    }

    @Transactional
    public long createTransfer(InventoryDtos.TransferRequest request) {
        master.requireWarehouse(request.fromWarehouseId());
        master.requireWarehouse(request.toWarehouseId());
        if (request.fromWarehouseId().equals(request.toWarehouseId())) {
            throw BizException.badRequest("调出和调入仓库不能相同");
        }
        long id = ids.next();
        Totals totals = totals(request.items());
        jdbc.update("""
                INSERT INTO inv_transfer
                    (id, tenant_id, code, from_warehouse_id, to_warehouse_id, biz_date, status,
                     total_quantity, total_amount, remark)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, id, TenantContext.tenantId(), "DB" + id, request.fromWarehouseId(),
                request.toWarehouseId(), request.bizDate(), totals.quantity(), totals.amount(),
                request.remark());
        writeTransferItems(id, request.items());
        events.emit("TRANSFER", id, "transfer.created", Map.of(
                "id", String.valueOf(id), "code", "DB" + id));
        return id;
    }

    @Transactional
    public void confirmTransfer(long id) {
        TransferRecord r = requireTransfer(id);
        if (!"DRAFT".equals(r.status())) {
            throw BizException.conflict("只有草稿调拨单可以确认");
        }
        for (var item : transferItems(id)) {
            long productId = Long.parseLong(item.productId());
            BigDecimal fromBefore = lock(productId, r.fromWarehouseId());
            if (fromBefore.compareTo(item.quantity()) < 0) {
                throw BizException.conflict("库存不足: " + item.productName());
            }
            setQuantity(productId, r.fromWarehouseId(),
                    fromBefore.subtract(item.quantity()));
            insertTransaction(item, r, r.fromWarehouseId(), "TRANSFER_OUT", "OUT", fromBefore,
                    fromBefore.subtract(item.quantity()));
            if (StringUtils.hasText(item.batchNo())) {
                batch(productId, r.fromWarehouseId(), item.batchNo(),
                        item.quantity().negate());
            }

            BigDecimal toBefore = lock(productId, r.toWarehouseId());
            setQuantity(productId, r.toWarehouseId(), toBefore.add(item.quantity()));
            insertTransaction(item, r, r.toWarehouseId(), "TRANSFER_IN", "IN", toBefore,
                    toBefore.add(item.quantity()));
            if (StringUtils.hasText(item.batchNo())) {
                batch(productId, r.toWarehouseId(), item.batchNo(), item.quantity());
            }
        }
        jdbc.update("""
                UPDATE inv_transfer SET status = 'CONFIRMED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        events.emit("TRANSFER", id, "transfer.confirmed", Map.of(
                "id", String.valueOf(id), "code", r.code()));
    }

    public PageResult<InventoryDtos.StocktakeView> pageStocktakes(InventoryQuery query) {
        MapSqlParameterSource params = baseParams(query);
        String where = baseWhere(query);
        Long total = named.queryForObject("SELECT COUNT(*) FROM inv_stocktake" + where,
                params, Long.class);
        List<InventoryDtos.StocktakeView> records = named.query(
                "SELECT id FROM inv_stocktake" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> viewStocktake(rs.getLong("id")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public InventoryDtos.StocktakeView viewStocktake(long id) {
        StocktakeRecord r = requireStocktake(id);
        return new InventoryDtos.StocktakeView(String.valueOf(id), r.code(),
                String.valueOf(r.warehouseId()), r.bizDate(), r.status(), r.totalQuantity(),
                r.diffQuantity(), r.remark(), r.createdAt(), stocktakeItems(id));
    }

    @Transactional
    public long createStocktake(InventoryDtos.StocktakeRequest request) {
        master.requireWarehouse(request.warehouseId());
        long id = ids.next();
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal diff = BigDecimal.ZERO;
        for (var item : request.items()) {
            total = total.add(item.actualQty());
            BigDecimal book = current(item.productId(), request.warehouseId());
            diff = diff.add(item.actualQty().subtract(book));
        }
        jdbc.update("""
                INSERT INTO inv_stocktake
                    (id, tenant_id, code, warehouse_id, biz_date, status, total_quantity,
                     diff_quantity, remark)
                VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, id, TenantContext.tenantId(), "PD" + id, request.warehouseId(),
                request.bizDate(), total, diff, request.remark());
        for (var item : request.items()) {
            BigDecimal book = current(item.productId(), request.warehouseId());
            jdbc.update("""
                    INSERT INTO inv_stocktake_item
                        (id, tenant_id, stocktake_id, product_id, product_name, unit,
                         book_qty, actual_qty, diff_qty, unit_price, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), id, item.productId(),
                    item.productName(), item.unit(), book, item.actualQty(),
                    item.actualQty().subtract(book), item.unitPrice(), item.remark());
        }
        events.emit("STOCKTAKE", id, "stocktake.created", Map.of(
                "id", String.valueOf(id), "code", "PD" + id));
        return id;
    }

    @Transactional
    public void confirmStocktake(long id) {
        StocktakeRecord r = requireStocktake(id);
        if (!"DRAFT".equals(r.status())) {
            throw BizException.conflict("只有草稿盘点单可以确认");
        }
        for (var item : stocktakeItems(id)) {
            long productId = Long.parseLong(item.productId());
            BigDecimal before = lock(productId, r.warehouseId());
            BigDecimal actual = item.actualQty();
            BigDecimal diff = actual.subtract(before);
            setQuantity(productId, r.warehouseId(), actual);
            if (diff.signum() != 0) {
                jdbc.update("""
                        INSERT INTO inv_inventory_transaction
                            (id, tenant_id, product_id, warehouse_id, biz_type, biz_id, biz_no,
                             direction, quantity, before_qty, after_qty, unit_price)
                        VALUES (?, ?, ?, ?, 'STOCKTAKE', ?, ?, ?, ?, ?, ?, ?)
                        """, ids.next(), TenantContext.tenantId(),
                        Long.valueOf(item.productId()), r.warehouseId(), r.id(), r.code(),
                        diff.signum() > 0 ? "IN" : "OUT", diff.abs(), before, actual,
                        item.unitPrice());
            }
        }
        jdbc.update("""
                UPDATE inv_stocktake SET status = 'CONFIRMED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        events.emit("STOCKTAKE", id, "stocktake.confirmed", Map.of(
                "id", String.valueOf(id), "code", r.code()));
    }

    private void writeTransferItems(long documentId, List<InventoryDtos.StockItemRequest> items) {
        for (var item : items) {
            BigDecimal amount = item.quantity().multiply(
                    item.unitPrice() == null ? BigDecimal.ZERO : item.unitPrice());
            jdbc.update("""
                    INSERT INTO inv_transfer_item
                        (id, tenant_id, transfer_id, product_id, product_name, batch_no, unit,
                         quantity, unit_price, amount, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), documentId, item.productId(),
                    item.productName(), item.batchNo(), item.unit(), item.quantity(),
                    item.unitPrice() == null ? BigDecimal.ZERO : item.unitPrice(), amount,
                    item.remark());
        }
    }

    private List<InventoryDtos.StockItemView> transferItems(long documentId) {
        return jdbc.query("""
                SELECT * FROM inv_transfer_item
                WHERE tenant_id = ? AND transfer_id = ? AND deleted_at IS NULL ORDER BY id
                """, (rs, rowNum) -> new InventoryDtos.StockItemView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getString("batch_no"), null, null,
                rs.getString("unit"), rs.getBigDecimal("quantity"),
                rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"),
                rs.getString("remark")), TenantContext.tenantId(), documentId);
    }

    private List<InventoryDtos.StocktakeItemView> stocktakeItems(long documentId) {
        return jdbc.query("""
                SELECT * FROM inv_stocktake_item
                WHERE tenant_id = ? AND stocktake_id = ? AND deleted_at IS NULL ORDER BY id
                """, (rs, rowNum) -> new InventoryDtos.StocktakeItemView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getString("unit"),
                rs.getBigDecimal("book_qty"), rs.getBigDecimal("actual_qty"),
                rs.getBigDecimal("diff_qty"), rs.getBigDecimal("unit_price"),
                rs.getString("remark")), TenantContext.tenantId(), documentId);
    }

    private BigDecimal current(long productId, long warehouseId) {
        List<BigDecimal> rows = jdbc.queryForList("""
                SELECT quantity FROM inv_inventory
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ?
                """, BigDecimal.class, TenantContext.tenantId(), productId, warehouseId);
        return rows.isEmpty() ? BigDecimal.ZERO : rows.get(0);
    }

    private BigDecimal lock(long productId, long warehouseId) {
        List<BigDecimal> rows = jdbc.queryForList("""
                SELECT quantity FROM inv_inventory
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ? FOR UPDATE
                """, BigDecimal.class, TenantContext.tenantId(), productId, warehouseId);
        if (rows.isEmpty()) {
            jdbc.update("""
                    INSERT INTO inv_inventory (id, tenant_id, product_id, warehouse_id, quantity)
                    VALUES (?, ?, ?, ?, 0)
                    """, ids.next(), TenantContext.tenantId(), productId, warehouseId);
            return BigDecimal.ZERO;
        }
        return rows.get(0);
    }

    private void setQuantity(long productId, long warehouseId, BigDecimal quantity) {
        jdbc.update("""
                UPDATE inv_inventory SET quantity = ?, updated_at = NOW(3)
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ?
                """, quantity, TenantContext.tenantId(), productId, warehouseId);
    }

    private void batch(long productId, long warehouseId, String batchNo, BigDecimal delta) {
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
                        (id, tenant_id, product_id, warehouse_id, batch_no, quantity)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), productId, warehouseId,
                    batchNo, delta);
            return;
        }
        BigDecimal after = ((BigDecimal) rows.get(0).get("quantity")).add(delta);
        if (after.signum() < 0) {
            throw BizException.conflict("批次库存不足: " + batchNo);
        }
        jdbc.update("UPDATE inv_stock_batch SET quantity = ?, updated_at = NOW(3) WHERE id = ?",
                after, rows.get(0).get("id"));
    }

    private void insertTransaction(InventoryDtos.StockItemView item, TransferRecord r,
                                   long warehouseId, String bizType, String direction,
                                   BigDecimal before, BigDecimal after) {
        jdbc.update("""
                INSERT INTO inv_inventory_transaction
                    (id, tenant_id, product_id, warehouse_id, biz_type, biz_id, biz_no,
                     batch_no, direction, quantity, before_qty, after_qty, unit_price)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ids.next(), TenantContext.tenantId(), Long.valueOf(item.productId()),
                warehouseId, bizType, r.id(), r.code(), item.batchNo(), direction,
                item.quantity(), before, after, item.unitPrice());
    }

    private MapSqlParameterSource baseParams(InventoryQuery query) {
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
        if (query.getWarehouseId() != null) {
            params.addValue("warehouseId", query.getWarehouseId());
        }
        return params;
    }

    private String baseWhere(InventoryQuery query) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND code LIKE :keyword");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
        }
        if (query.getWarehouseId() != null) {
            where.append(" AND warehouse_id = :warehouseId");
        }
        return where.toString();
    }

    private TransferRecord requireTransfer(long id) {
        List<TransferRecord> rows = jdbc.query("""
                SELECT * FROM inv_transfer WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new TransferRecord(rs.getLong("id"), rs.getString("code"),
                rs.getLong("from_warehouse_id"), rs.getLong("to_warehouse_id"),
                rs.getObject("biz_date", LocalDate.class), rs.getString("status"),
                rs.getBigDecimal("total_quantity"), rs.getBigDecimal("total_amount"),
                rs.getString("remark"), rs.getObject("created_at", LocalDateTime.class)),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("调拨单不存在");
        }
        return rows.get(0);
    }

    private StocktakeRecord requireStocktake(long id) {
        List<StocktakeRecord> rows = jdbc.query("""
                SELECT * FROM inv_stocktake WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new StocktakeRecord(rs.getLong("id"), rs.getString("code"),
                rs.getLong("warehouse_id"), rs.getObject("biz_date", LocalDate.class),
                rs.getString("status"), rs.getBigDecimal("total_quantity"),
                rs.getBigDecimal("diff_quantity"), rs.getString("remark"),
                rs.getObject("created_at", LocalDateTime.class)), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("盘点单不存在");
        }
        return rows.get(0);
    }

    private static Totals totals(List<InventoryDtos.StockItemRequest> items) {
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal amount = BigDecimal.ZERO;
        for (var item : items) {
            quantity = quantity.add(item.quantity());
            amount = amount.add(item.quantity().multiply(
                    item.unitPrice() == null ? BigDecimal.ZERO : item.unitPrice()));
        }
        return new Totals(quantity, amount);
    }

    private record Totals(BigDecimal quantity, BigDecimal amount) {
    }

    private record TransferRecord(long id, String code, long fromWarehouseId, long toWarehouseId,
                                  LocalDate bizDate, String status, BigDecimal totalQuantity,
                                  BigDecimal totalAmount, String remark,
                                  LocalDateTime createdAt) {
    }

    private record StocktakeRecord(long id, String code, long warehouseId, LocalDate bizDate,
                                   String status, BigDecimal totalQuantity, BigDecimal diffQuantity,
                                   String remark, LocalDateTime createdAt) {
    }
}
