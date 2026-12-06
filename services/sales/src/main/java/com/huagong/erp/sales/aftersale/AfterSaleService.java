package com.huagong.erp.sales.aftersale;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.sales.DocumentQuery;
import com.huagong.erp.sales.SalesDtos;
import com.huagong.erp.sales.SalesEvents;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class AfterSaleService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final SalesEvents events;

    public AfterSaleService(JdbcTemplate jdbc, IdGenerator ids, SalesEvents events) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.events = events;
    }

    public PageResult<SalesDtos.AfterSaleView> page(DocumentQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (ticket_no LIKE :keyword OR description LIKE :keyword)");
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
        if (query.getCompanyId() != null) {
            where.append(" AND company_id = :companyId");
            params.addValue("companyId", query.getCompanyId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM sal_after_sale" + where,
                params, Long.class);
        List<SalesDtos.AfterSaleView> records = named.query(
                "SELECT * FROM sal_after_sale" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> view(rs.getLong("id"), map(rs)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public SalesDtos.AfterSaleView view(long id) {
        return view(id, require(id));
    }

    @Transactional
    public long create(SalesDtos.AfterSaleRequest request, Long companyId) {
        long id = ids.next();
        Long ownerId = TenantContext.userId() > 0 ? TenantContext.userId() : null;
        jdbc.update("""
                INSERT INTO sal_after_sale
                    (id, tenant_id, company_id, ticket_no, customer_id, contract_id, type,
                     status, description, resolution, owner_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), companyId, "AS" + id,
                request.customerId(), request.contractId(),
                StringUtils.hasText(request.type()) ? request.type() : "REPAIR",
                StringUtils.hasText(request.status()) ? request.status() : "OPEN",
                request.description(), request.resolution(), ownerId);
        events.emit("AFTER_SALE", id, "after_sale.created", Map.of(
                "id", String.valueOf(id), "ticketNo", "AS" + id));
        return id;
    }

    @Transactional
    public void update(long id, SalesDtos.AfterSaleRequest request) {
        require(id);
        String status = StringUtils.hasText(request.status()) ? request.status() : "OPEN";
        jdbc.update("""
                UPDATE sal_after_sale SET customer_id = ?, contract_id = ?, type = ?,
                    status = ?, description = ?, resolution = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.customerId(), request.contractId(),
                StringUtils.hasText(request.type()) ? request.type() : "REPAIR",
                status, request.description(), request.resolution(), id,
                TenantContext.tenantId());
        events.emit("AFTER_SALE", id, "after_sale.updated", Map.of(
                "id", String.valueOf(id), "status", status));
    }

    @Transactional
    public void delete(long id) {
        require(id);
        jdbc.update("""
                UPDATE sal_after_sale SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        events.emit("AFTER_SALE", id, "after_sale.deleted", Map.of("id", String.valueOf(id)));
    }

    private SalesDtos.AfterSaleView view(long id, AfterSaleRecord r) {
        return new SalesDtos.AfterSaleView(String.valueOf(id),
                r.companyId() == null ? null : String.valueOf(r.companyId()), r.ticketNo(),
                r.customerId() == null ? null : String.valueOf(r.customerId()),
                r.contractId() == null ? null : String.valueOf(r.contractId()),
                r.type(), r.status(), r.description(), r.resolution(),
                r.ownerId() == null ? null : String.valueOf(r.ownerId()), r.createdAt());
    }

    private AfterSaleRecord require(long id) {
        List<AfterSaleRecord> rows = jdbc.query("""
                SELECT * FROM sal_after_sale
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> map(rs), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("售后单不存在");
        }
        return rows.get(0);
    }

    private static AfterSaleRecord map(java.sql.ResultSet rs) {
        try {
            return new AfterSaleRecord(rs.getLong("id"),
                    rs.getObject("company_id", Long.class), rs.getString("ticket_no"),
                    rs.getObject("customer_id", Long.class),
                    rs.getObject("contract_id", Long.class), rs.getString("type"),
                    rs.getString("status"), rs.getString("description"),
                    rs.getString("resolution"), rs.getObject("owner_id", Long.class),
                    rs.getObject("created_at", LocalDateTime.class));
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private record AfterSaleRecord(
            long id, Long companyId, String ticketNo, Long customerId, Long contractId,
            String type, String status, String description, String resolution, Long ownerId,
            LocalDateTime createdAt
    ) {
    }
}
