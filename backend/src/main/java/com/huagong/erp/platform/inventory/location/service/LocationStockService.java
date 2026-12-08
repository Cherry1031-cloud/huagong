package com.huagong.erp.platform.inventory.location.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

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

    public List<LocationStockRow> stock(Long warehouseId, Long locationId) {
        StringBuilder sql = new StringBuilder("""
                SELECT s.product_id, p.code AS product_code, p.name AS product_name,
                       s.warehouse_id, w.name AS warehouse_name, s.location_id,
                       l.code AS location_code, l.name AS location_name, s.quantity
                FROM inv_location_stock s
                JOIN inv_product p ON p.id = s.product_id AND p.tenant_id = s.tenant_id
                JOIN inv_warehouse w ON w.id = s.warehouse_id AND w.tenant_id = s.tenant_id
                JOIN inv_location l ON l.id = s.location_id AND l.tenant_id = s.tenant_id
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
