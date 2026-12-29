package com.huagong.erp.platform.inventory.location.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.inventory.location.dto.LocationMoveRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** Location-level quantities, kept in sync with stock-in/out documents. */
@Service
public class LocationStockService {

    private final JdbcTemplate jdbc;

    public LocationStockService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void increase(Long productId, Long warehouseId, Long locationId,
                         BigDecimal quantity) {
        if (locationId == null || quantity == null || quantity.signum() <= 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO inv_location_stock
                    (id, tenant_id, product_id, warehouse_id, location_id, quantity)
                VALUES (?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE quantity = quantity + VALUES(quantity)
                """, IdWorker.getId(), TenantContext.getOrDefault(), productId,
                warehouseId, locationId, quantity);
    }

    public void decrease(Long productId, Long warehouseId, Long locationId,
                         BigDecimal quantity) {
        if (locationId == null || quantity == null || quantity.signum() <= 0) {
            return;
        }
        int updated = jdbc.update("""
                UPDATE inv_location_stock SET quantity = quantity - ?
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ?
                  AND location_id = ? AND quantity >= ?
                """, quantity, TenantContext.getOrDefault(), productId, warehouseId,
                locationId, quantity);
        if (updated == 0) {
            throw BizException.conflict("库位库存不足，无法出库");
        }
    }

    /**
     * Reduces location quantities for a document that does not carry a
     * location (sales delivery, purchase return). Locations are consumed in id
     * order; the unassigned remainder stays at warehouse level.
     */
    @Transactional
    public void decreaseAcrossLocations(Long productId, Long warehouseId, BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            return;
        }
        BigDecimal remaining = quantity;
        java.util.List<java.util.Map<String, Object>> rows = jdbc.queryForList("""
                SELECT location_id, quantity FROM inv_location_stock
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ? AND quantity > 0
                ORDER BY location_id
                """, TenantContext.getOrDefault(), productId, warehouseId);
        for (java.util.Map<String, Object> row : rows) {
            if (remaining.signum() <= 0) {
                break;
            }
            Long locationId = ((Number) row.get("location_id")).longValue();
            BigDecimal available = (BigDecimal) row.get("quantity");
            BigDecimal take = available.min(remaining);
            int updated = jdbc.update("""
                    UPDATE inv_location_stock SET quantity = quantity - ?
                    WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ?
                      AND location_id = ? AND quantity >= ?
                    """, take, TenantContext.getOrDefault(), productId, warehouseId,
                    locationId, take);
            if (updated > 0) {
                remaining = remaining.subtract(take);
            }
        }
    }

    /**
     * Restores location quantities on sales return so warehouse-level, batch and location sub-ledgers stay aligned.
     * Replenishes existing locations in id order; skips when the warehouse has no location records.
     */
    @Transactional
    public void increaseAcrossLocations(Long productId, Long warehouseId, BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            return;
        }
        java.util.List<java.util.Map<String, Object>> rows = jdbc.queryForList("""
                SELECT location_id FROM inv_location_stock
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ?
                ORDER BY location_id
                LIMIT 1
                """, TenantContext.getOrDefault(), productId, warehouseId);
        if (rows.isEmpty()) {
            return;
        }
        Long locationId = ((Number) rows.get(0).get("location_id")).longValue();
        increase(productId, warehouseId, locationId, quantity);
    }

    @Transactional
    public void upbin(LocationMoveRequest request) {
        requireLocation(request.toLocationId(), request.warehouseId());
        BigDecimal unscoped = unassigned(request.productId(), request.warehouseId());
        if (unscoped.compareTo(request.quantity()) < 0) {
            throw BizException.conflict("未分配库位库存不足，无法上架");
        }
        increase(request.productId(), request.warehouseId(), request.toLocationId(),
                request.quantity());
    }

    @Transactional
    public void pick(LocationMoveRequest request) {
        requireLocation(request.fromLocationId(), request.warehouseId());
        decrease(request.productId(), request.warehouseId(), request.fromLocationId(),
                request.quantity());
    }

    @Transactional
    public void move(LocationMoveRequest request) {
        requireLocation(request.fromLocationId(), request.warehouseId());
        requireLocation(request.toLocationId(), request.warehouseId());
        if (request.fromLocationId().equals(request.toLocationId())) {
            throw BizException.badRequest("源库位与目标库位不能相同");
        }
        decrease(request.productId(), request.warehouseId(), request.fromLocationId(),
                request.quantity());
        increase(request.productId(), request.warehouseId(), request.toLocationId(),
                request.quantity());
    }

    private BigDecimal unassigned(Long productId, Long warehouseId) {
        BigDecimal total = jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0) FROM inv_inventory
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ? AND deleted_at IS NULL
                """, BigDecimal.class, TenantContext.getOrDefault(), productId, warehouseId);
        BigDecimal assigned = jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0) FROM inv_location_stock
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ?
                """, BigDecimal.class, TenantContext.getOrDefault(), productId, warehouseId);
        return (total == null ? BigDecimal.ZERO : total)
                .subtract(assigned == null ? BigDecimal.ZERO : assigned);
    }

    private void requireLocation(Long locationId, Long warehouseId) {
        if (locationId == null) {
            throw BizException.badRequest("库位不能为空");
        }
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM inv_location
                WHERE id = ? AND tenant_id = ? AND warehouse_id = ? AND deleted_at IS NULL
                """, Long.class, locationId, TenantContext.getOrDefault(), warehouseId);
        if (count == null || count == 0) {
            throw BizException.badRequest("库位不存在或不属于该仓库");
        }
    }

    public List<LocationStockRow> stock(Long warehouseId, Long locationId) {
        StringBuilder sql = new StringBuilder("""
                SELECT s.product_id, p.code AS product_code, p.name AS product_name,
                       s.warehouse_id, w.name AS warehouse_name, s.location_id,
                       l.code AS location_code, l.name AS location_name, s.quantity
                FROM inv_location_stock s
                JOIN inv_product p ON p.id = s.product_id AND p.tenant_id = s.tenant_id
                JOIN inv_warehouse w ON w.id = s.warehouse_id AND w.tenant_id = s.tenant_id
                JOIN inv_location l ON l.id = s.location_id AND l.tenant_id = s.tenant_id
                  AND l.deleted_at IS NULL
                WHERE s.tenant_id = ?
                """);
        List<Object> args = new java.util.ArrayList<>();
        args.add(TenantContext.getOrDefault());
        if (warehouseId != null) {
            sql.append(" AND s.warehouse_id = ?");
            args.add(warehouseId);
        }
        if (locationId != null) {
            sql.append(" AND s.location_id = ?");
            args.add(locationId);
        }
        sql.append(" ORDER BY w.code, l.code, p.code");
        return jdbc.query(sql.toString(), (rs, rowNum) -> new LocationStockRow(
                rs.getLong("product_id"), rs.getString("product_code"),
                rs.getString("product_name"), rs.getLong("warehouse_id"),
                rs.getString("warehouse_name"), rs.getLong("location_id"),
                rs.getString("location_code"), rs.getString("location_name"),
                rs.getBigDecimal("quantity")), args.toArray());
    }

    public record LocationStockRow(Long productId, String productCode, String productName,
                                   Long warehouseId, String warehouseName,
                                   Long locationId, String locationCode, String locationName,
                                   BigDecimal quantity) {
    }
}
