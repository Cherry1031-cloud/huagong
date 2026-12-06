package com.huagong.erp.inventory.master;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.inventory.InventoryDtos;
import com.huagong.erp.inventory.InventoryEvents;
import com.huagong.erp.inventory.InventoryQuery;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class MasterDataService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final InventoryEvents events;

    public MasterDataService(JdbcTemplate jdbc, IdGenerator ids, InventoryEvents events) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.events = events;
    }

    public PageResult<InventoryDtos.ProductView> products(InventoryQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        String where = " WHERE tenant_id = :tenantId AND deleted_at IS NULL"
                + (StringUtils.hasText(query.getKeyword())
                ? " AND (name LIKE :keyword OR code LIKE :keyword OR barcode LIKE :keyword)" : "");
        if (StringUtils.hasText(query.getKeyword())) {
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM inv_product" + where,
                params, Long.class);
        List<InventoryDtos.ProductView> records = named.query("SELECT * FROM inv_product"
                        + where + " ORDER BY id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new InventoryDtos.ProductView(
                        String.valueOf(rs.getLong("id")), rs.getString("code"),
                        rs.getString("name"), rs.getString("spec"), rs.getString("category"),
                        rs.getString("unit"), rs.getString("barcode"),
                        rs.getBigDecimal("purchase_price"), rs.getBigDecimal("sale_price"),
                        rs.getBigDecimal("safety_stock"), rs.getInt("status"),
                        rs.getString("remark")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createProduct(InventoryDtos.ProductRequest request) {
        long id = ids.next();
        String code = StringUtils.hasText(request.code()) ? request.code() : "CP" + id;
        jdbc.update("""
                INSERT INTO inv_product
                    (id, tenant_id, code, name, spec, category, unit, barcode,
                     purchase_price, sale_price, safety_stock, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), code, request.name(), request.spec(),
                request.category(), request.unit(), request.barcode(),
                nz(request.purchasePrice()), nz(request.salePrice()), nz(request.safetyStock()),
                request.status() == null ? 1 : request.status(), request.remark());
        events.emit("PRODUCT", id, "product.created", Map.of(
                "id", String.valueOf(id), "code", code, "name", request.name()));
        return id;
    }

    @Transactional
    public void updateProduct(long id, InventoryDtos.ProductRequest request) {
        requireProduct(id);
        int updated = jdbc.update("""
                UPDATE inv_product SET code = COALESCE(?, code), name = ?, spec = ?, category = ?,
                    unit = ?, barcode = ?, purchase_price = ?, sale_price = ?, safety_stock = ?,
                    status = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, StringUtils.hasText(request.code()) ? request.code() : null,
                request.name(), request.spec(), request.category(), request.unit(),
                request.barcode(), nz(request.purchasePrice()), nz(request.salePrice()),
                nz(request.safetyStock()), request.status() == null ? 1 : request.status(),
                request.remark(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("产品不存在");
        }
        events.emit("PRODUCT", id, "product.updated", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void deleteProduct(long id) {
        requireProduct(id);
        jdbc.update("""
                UPDATE inv_product SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    public PageResult<InventoryDtos.WarehouseView> warehouses(InventoryQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        String where = " WHERE tenant_id = :tenantId AND deleted_at IS NULL"
                + (StringUtils.hasText(query.getKeyword())
                ? " AND (name LIKE :keyword OR code LIKE :keyword)" : "");
        if (StringUtils.hasText(query.getKeyword())) {
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM inv_warehouse" + where,
                params, Long.class);
        List<InventoryDtos.WarehouseView> records = named.query("SELECT * FROM inv_warehouse"
                        + where + " ORDER BY id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new InventoryDtos.WarehouseView(
                        String.valueOf(rs.getLong("id")), rs.getString("code"),
                        rs.getString("name"), rs.getString("address"), rs.getString("manager"),
                        rs.getString("phone"), rs.getInt("status"), rs.getString("remark")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createWarehouse(InventoryDtos.WarehouseRequest request) {
        long id = ids.next();
        String code = StringUtils.hasText(request.code()) ? request.code() : "WH" + id;
        jdbc.update("""
                INSERT INTO inv_warehouse
                    (id, tenant_id, code, name, address, manager, phone, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), code, request.name(), request.address(),
                request.manager(), request.phone(),
                request.status() == null ? 1 : request.status(), request.remark());
        events.emit("WAREHOUSE", id, "warehouse.created", Map.of(
                "id", String.valueOf(id), "code", code));
        return id;
    }

    @Transactional
    public void updateWarehouse(long id, InventoryDtos.WarehouseRequest request) {
        requireWarehouse(id);
        int updated = jdbc.update("""
                UPDATE inv_warehouse SET code = COALESCE(?, code), name = ?, address = ?,
                    manager = ?, phone = ?, status = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, StringUtils.hasText(request.code()) ? request.code() : null,
                request.name(), request.address(), request.manager(), request.phone(),
                request.status() == null ? 1 : request.status(), request.remark(), id,
                TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("仓库不存在");
        }
    }

    @Transactional
    public void deleteWarehouse(long id) {
        requireWarehouse(id);
        jdbc.update("""
                UPDATE inv_warehouse SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    public List<InventoryDtos.LocationView> locations(long warehouseId) {
        requireWarehouse(warehouseId);
        return jdbc.query("""
                SELECT * FROM inv_location
                WHERE tenant_id = ? AND warehouse_id = ? AND deleted_at IS NULL
                ORDER BY code
                """, (rs, rowNum) -> new InventoryDtos.LocationView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("warehouse_id")),
                rs.getString("code"), rs.getString("name"), rs.getInt("status"),
                rs.getString("remark")), TenantContext.tenantId(), warehouseId);
    }

    @Transactional
    public long createLocation(InventoryDtos.LocationRequest request) {
        requireWarehouse(request.warehouseId());
        long id = ids.next();
        jdbc.update("""
                INSERT INTO inv_location
                    (id, tenant_id, warehouse_id, code, name, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.warehouseId(), request.code(),
                request.name(), request.status() == null ? 1 : request.status(),
                request.remark());
        return id;
    }

    @Transactional
    public void updateLocation(long id, InventoryDtos.LocationRequest request) {
        requireWarehouse(request.warehouseId());
        jdbc.update("""
                UPDATE inv_location SET warehouse_id = ?, code = ?, name = ?, status = ?,
                    remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.warehouseId(), request.code(), request.name(),
                request.status() == null ? 1 : request.status(), request.remark(), id,
                TenantContext.tenantId());
    }

    @Transactional
    public void deleteLocation(long id) {
        jdbc.update("""
                UPDATE inv_location SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    public void requireProduct(long id) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM inv_product
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, Integer.class, id, TenantContext.tenantId());
        if (count == null || count == 0) {
            throw BizException.notFound("产品不存在");
        }
    }

    public void requireWarehouse(long id) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM inv_warehouse
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, Integer.class, id, TenantContext.tenantId());
        if (count == null || count == 0) {
            throw BizException.notFound("仓库不存在");
        }
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
