package com.huagong.erp.inventory.serial;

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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Serial-number registry. Document binding is manual for now: stock-in/out
 * documents do not yet create or move serials automatically.
 */
@Service
public class SerialService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final InventoryEvents events;

    public SerialService(JdbcTemplate jdbc, IdGenerator ids, InventoryEvents events) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.events = events;
    }

    public PageResult<InventoryDtos.SerialView> page(InventoryQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND serial_no LIKE :keyword");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.getProductId() != null) {
            where.append(" AND product_id = :productId");
            params.addValue("productId", query.getProductId());
        }
        if (query.getWarehouseId() != null) {
            where.append(" AND warehouse_id = :warehouseId");
            params.addValue("warehouseId", query.getWarehouseId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM inv_serial_number" + where,
                params, Long.class);
        List<InventoryDtos.SerialView> records = named.query("SELECT * FROM inv_serial_number"
                        + where + " ORDER BY id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new InventoryDtos.SerialView(
                        String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("product_id")),
                        String.valueOf(rs.getLong("warehouse_id")), rs.getString("batch_no"),
                        rs.getString("serial_no"), rs.getString("status"),
                        rs.getString("source_biz_type"),
                        rs.getObject("source_biz_id") == null ? null
                                : String.valueOf(rs.getLong("source_biz_id")),
                        rs.getObject("created_at", LocalDateTime.class)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long create(InventoryDtos.SerialRequest request) {
        long id = ids.next();
        jdbc.update("""
                INSERT INTO inv_serial_number
                    (id, tenant_id, product_id, warehouse_id, batch_no, serial_no, status,
                     source_biz_type, source_biz_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.productId(), request.warehouseId(),
                request.batchNo(), request.serialNo(),
                StringUtils.hasText(request.status()) ? request.status() : "IN_STOCK",
                request.sourceBizType(), request.sourceBizId());
        events.emit("SERIAL", id, "serial.created", Map.of(
                "id", String.valueOf(id), "serialNo", request.serialNo()));
        return id;
    }

    @Transactional
    public void update(long id, InventoryDtos.SerialRequest request) {
        int updated = jdbc.update("""
                UPDATE inv_serial_number SET product_id = ?, warehouse_id = ?, batch_no = ?,
                    serial_no = ?, status = ?, source_biz_type = ?, source_biz_id = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.productId(), request.warehouseId(), request.batchNo(),
                request.serialNo(),
                StringUtils.hasText(request.status()) ? request.status() : "IN_STOCK",
                request.sourceBizType(), request.sourceBizId(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("序列号不存在");
        }
    }

    @Transactional
    public void delete(long id) {
        jdbc.update("""
                UPDATE inv_serial_number SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }
}
