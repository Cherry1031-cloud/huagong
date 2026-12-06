package com.huagong.erp.sales.sreturn;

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
public class ReturnService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final SalesItemRepository items;
    private final SalesEvents events;

    public ReturnService(JdbcTemplate jdbc, IdGenerator ids, SalesItemRepository items,
                         SalesEvents events) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.items = items;
        this.events = events;
    }

    public PageResult<SalesDtos.ReturnView> page(DocumentQuery query) {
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
        if (query.getCustomerId() != null) {
            where.append(" AND customer_id = :customerId");
            params.addValue("customerId", query.getCustomerId());
        }
        if (query.getContractId() != null) {
            where.append(" AND contract_id = :contractId");
            params.addValue("contractId", query.getContractId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM sal_return" + where,
                params, Long.class);
        List<SalesDtos.ReturnView> records = named.query(
                "SELECT * FROM sal_return" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> view(rs.getLong("id"), map(rs)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public SalesDtos.ReturnView view(long id) {
        return view(id, require(id));
    }

    @Transactional
    public long create(SalesDtos.ReturnRequest request) {
        Totals totals = totals(request.items());
        long id = ids.next();
        jdbc.update("""
                INSERT INTO sal_return
                    (id, tenant_id, code, customer_id, contract_id, warehouse_id, return_date,
                     status, total_quantity, total_amount, reason, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), "XT" + id, request.customerId(),
                request.contractId(), request.warehouseId(), request.returnDate(),
                totals.quantity(), totals.amount(), request.reason(), request.remark());
        items.writeReturnItems(TenantContext.tenantId(), id, request.items());
        events.emit("SALES_RETURN", id, "return.created", Map.of(
                "id", String.valueOf(id), "code", "XT" + id,
                "customerId", String.valueOf(request.customerId())));
        return id;
    }

    @Transactional
    public void update(long id, SalesDtos.ReturnRequest request) {
        ReturnRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿退货单可以修改");
        }
        Totals totals = totals(request.items());
        jdbc.update("""
                UPDATE sal_return SET customer_id = ?, contract_id = ?, warehouse_id = ?,
                    return_date = ?, total_quantity = ?, total_amount = ?, reason = ?,
                    remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.customerId(), request.contractId(), request.warehouseId(),
                request.returnDate(), totals.quantity(), totals.amount(), request.reason(),
                request.remark(), id, TenantContext.tenantId());
        items.deleteReturnItems(TenantContext.tenantId(), id);
        items.writeReturnItems(TenantContext.tenantId(), id, request.items());
        events.emit("SALES_RETURN", id, "return.updated", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void delete(long id) {
        ReturnRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿退货单可以删除");
        }
        jdbc.update("""
                UPDATE sal_return SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        items.deleteReturnItems(TenantContext.tenantId(), id);
        events.emit("SALES_RETURN", id, "return.deleted", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void confirm(long id) {
        ReturnRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿退货单可以确认");
        }
        jdbc.update("""
                UPDATE sal_return SET status = 'CONFIRMED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        List<Map<String, Object>> lines = new ArrayList<>();
        for (LineItemView item : items.returnItems(TenantContext.tenantId(), id)) {
            lines.add(Map.of("productId", item.productId(), "quantity", item.quantity(),
                    "amount", item.amountInclTax()));
        }
        events.emit("SALES_RETURN", id, "return.confirmed", Map.of(
                "id", String.valueOf(id), "code", record.code(),
                "customerId", String.valueOf(record.customerId()),
                "warehouseId", String.valueOf(record.warehouseId()),
                "totalAmount", record.totalAmount(), "lines", lines));
    }

    private static Totals totals(List<LineItemRequest> lines) {
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal amount = BigDecimal.ZERO;
        for (LineItemRequest line : lines) {
            BigDecimal qty = ItemMath.nz(line.quantity());
            quantity = quantity.add(qty);
            amount = amount.add(qty.multiply(ItemMath.nz(line.unitPrice())));
        }
        return new Totals(quantity, amount);
    }

    private SalesDtos.ReturnView view(long id, ReturnRecord r) {
        return new SalesDtos.ReturnView(String.valueOf(id), r.code(),
                String.valueOf(r.customerId()), r.contractId() == null ? null
                : String.valueOf(r.contractId()), String.valueOf(r.warehouseId()),
                r.returnDate(), r.status(), r.totalQuantity(), r.totalAmount(), r.reason(),
                r.remark(), r.createdAt(), items.returnItems(TenantContext.tenantId(), id));
    }

    private ReturnRecord require(long id) {
        List<ReturnRecord> rows = jdbc.query("""
                SELECT * FROM sal_return
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> map(rs), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("退货单不存在");
        }
        return rows.get(0);
    }

    private static ReturnRecord map(java.sql.ResultSet rs) {
        try {
            return new ReturnRecord(rs.getLong("id"), rs.getString("code"),
                    rs.getLong("customer_id"), rs.getObject("contract_id", Long.class),
                    rs.getLong("warehouse_id"),
                    rs.getObject("return_date", LocalDate.class), rs.getString("status"),
                    rs.getBigDecimal("total_quantity"), rs.getBigDecimal("total_amount"),
                    rs.getString("reason"), rs.getString("remark"),
                    rs.getObject("created_at", LocalDateTime.class));
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private record Totals(BigDecimal quantity, BigDecimal amount) {
    }

    private record ReturnRecord(
            long id, String code, long customerId, Long contractId, long warehouseId,
            LocalDate returnDate, String status, BigDecimal totalQuantity,
            BigDecimal totalAmount, String reason, String remark, LocalDateTime createdAt
    ) {
    }
}
