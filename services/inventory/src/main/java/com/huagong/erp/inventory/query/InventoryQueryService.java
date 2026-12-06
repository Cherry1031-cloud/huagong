package com.huagong.erp.inventory.query;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.inventory.InventoryDtos;
import com.huagong.erp.inventory.InventoryQuery;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class InventoryQueryService {

    private final NamedParameterJdbcTemplate named;

    public InventoryQueryService(org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    public PageResult<InventoryDtos.InventoryView> inventory(InventoryQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE i.tenant_id = :tenantId"
                + " AND i.deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (p.name LIKE :keyword OR p.code LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (query.getWarehouseId() != null) {
            where.append(" AND i.warehouse_id = :warehouseId");
            params.addValue("warehouseId", query.getWarehouseId());
        }
        if (query.getProductId() != null) {
            where.append(" AND i.product_id = :productId");
            params.addValue("productId", query.getProductId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM inv_inventory i"
                + " JOIN inv_product p ON p.id = i.product_id AND p.tenant_id = i.tenant_id"
                + where, params, Long.class);
        List<InventoryDtos.InventoryView> records = named.query("""
                SELECT i.*, p.code AS product_code, p.name AS product_name, p.spec, p.unit,
                       p.safety_stock, w.name AS warehouse_name
                FROM inv_inventory i
                JOIN inv_product p ON p.id = i.product_id AND p.tenant_id = i.tenant_id
                JOIN inv_warehouse w ON w.id = i.warehouse_id AND w.tenant_id = i.tenant_id
                """ + where + " ORDER BY p.name, w.name LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new InventoryDtos.InventoryView(
                        String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                        rs.getString("product_code"), rs.getString("product_name"),
                        rs.getString("spec"), rs.getString("unit"),
                        String.valueOf(rs.getLong("warehouse_id")), rs.getString("warehouse_name"),
                        rs.getBigDecimal("quantity"), rs.getBigDecimal("safety_stock")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public PageResult<InventoryDtos.TransactionView> transactions(InventoryQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE t.tenant_id = :tenantId");
        if (query.getWarehouseId() != null) {
            where.append(" AND t.warehouse_id = :warehouseId");
            params.addValue("warehouseId", query.getWarehouseId());
        }
        if (query.getProductId() != null) {
            where.append(" AND t.product_id = :productId");
            params.addValue("productId", query.getProductId());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (t.biz_no LIKE :keyword OR p.name LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM inv_inventory_transaction t"
                + " JOIN inv_product p ON p.id = t.product_id AND p.tenant_id = t.tenant_id"
                + where, params, Long.class);
        List<InventoryDtos.TransactionView> records = named.query("""
                SELECT t.*, p.name AS product_name, w.name AS warehouse_name
                FROM inv_inventory_transaction t
                JOIN inv_product p ON p.id = t.product_id AND p.tenant_id = t.tenant_id
                JOIN inv_warehouse w ON w.id = t.warehouse_id AND w.tenant_id = t.tenant_id
                """ + where + " ORDER BY t.occurred_at DESC, t.id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new InventoryDtos.TransactionView(
                        String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                        rs.getString("product_name"), String.valueOf(rs.getLong("warehouse_id")),
                        rs.getString("warehouse_name"), rs.getString("biz_type"),
                        rs.getObject("biz_id") == null ? null
                                : String.valueOf(rs.getLong("biz_id")),
                        rs.getString("biz_no"), rs.getString("batch_no"),
                        rs.getObject("expiry_date", LocalDate.class), rs.getString("direction"),
                        rs.getBigDecimal("quantity"), rs.getBigDecimal("before_qty"),
                        rs.getBigDecimal("after_qty"), rs.getBigDecimal("unit_price"),
                        rs.getObject("occurred_at", LocalDateTime.class)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public PageResult<InventoryDtos.BatchView> batches(InventoryQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE b.tenant_id = :tenantId"
                + " AND b.deleted_at IS NULL");
        if (query.getWarehouseId() != null) {
            where.append(" AND b.warehouse_id = :warehouseId");
            params.addValue("warehouseId", query.getWarehouseId());
        }
        if (query.getProductId() != null) {
            where.append(" AND b.product_id = :productId");
            params.addValue("productId", query.getProductId());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (b.batch_no LIKE :keyword OR p.name LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM inv_stock_batch b"
                + " JOIN inv_product p ON p.id = b.product_id AND p.tenant_id = b.tenant_id"
                + where, params, Long.class);
        List<InventoryDtos.BatchView> records = named.query("""
                SELECT b.*, p.name AS product_name
                FROM inv_stock_batch b
                JOIN inv_product p ON p.id = b.product_id AND p.tenant_id = b.tenant_id
                """ + where + " ORDER BY b.expiry_date IS NULL, b.expiry_date, b.id"
                        + " LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new InventoryDtos.BatchView(
                        String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                        rs.getString("product_name"), String.valueOf(rs.getLong("warehouse_id")),
                        rs.getString("batch_no"),
                        rs.getObject("production_date", LocalDate.class),
                        rs.getObject("expiry_date", LocalDate.class),
                        rs.getBigDecimal("quantity")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }
}
