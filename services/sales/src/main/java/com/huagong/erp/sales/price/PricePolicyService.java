package com.huagong.erp.sales.price;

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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
public class PricePolicyService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final SalesEvents events;

    public PricePolicyService(JdbcTemplate jdbc, IdGenerator ids, SalesEvents events) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.events = events;
    }

    public PageResult<SalesDtos.PricePolicyView> page(DocumentQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        String where = " WHERE tenant_id = :tenantId AND deleted_at IS NULL"
                + (StringUtils.hasText(query.getKeyword()) ? " AND name LIKE :keyword" : "");
        if (StringUtils.hasText(query.getKeyword())) {
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM sal_price_policy" + where,
                params, Long.class);
        List<SalesDtos.PricePolicyView> records = named.query(
                "SELECT * FROM sal_price_policy" + where
                        + " ORDER BY priority DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> map(rs));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long create(SalesDtos.PricePolicyRequest request) {
        long id = ids.next();
        jdbc.update("""
                INSERT INTO sal_price_policy
                    (id, tenant_id, name, customer_id, product_id, discount_rate, min_quantity,
                     priority, start_date, end_date, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.name(), request.customerId(),
                request.productId(), nz(request.discountRate()), nz(request.minQuantity()),
                request.priority() == null ? 0 : request.priority(), request.startDate(),
                request.endDate(), request.status() == null ? 1 : request.status(),
                request.remark());
        events.emit("PRICE_POLICY", id, "price_policy.created", Map.of(
                "id", String.valueOf(id), "name", request.name()));
        return id;
    }

    @Transactional
    public void update(long id, SalesDtos.PricePolicyRequest request) {
        int updated = jdbc.update("""
                UPDATE sal_price_policy SET name = ?, customer_id = ?, product_id = ?,
                    discount_rate = ?, min_quantity = ?, priority = ?, start_date = ?,
                    end_date = ?, status = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.name(), request.customerId(), request.productId(),
                nz(request.discountRate()), nz(request.minQuantity()),
                request.priority() == null ? 0 : request.priority(), request.startDate(),
                request.endDate(), request.status() == null ? 1 : request.status(),
                request.remark(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("价格策略不存在");
        }
    }

    @Transactional
    public void delete(long id) {
        jdbc.update("""
                UPDATE sal_price_policy SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    private static SalesDtos.PricePolicyView map(java.sql.ResultSet rs) {
        try {
            return new SalesDtos.PricePolicyView(
                    String.valueOf(rs.getLong("id")), rs.getString("name"),
                    rs.getObject("customer_id") == null ? null
                            : String.valueOf(rs.getLong("customer_id")),
                    rs.getObject("product_id") == null ? null
                            : String.valueOf(rs.getLong("product_id")),
                    rs.getBigDecimal("discount_rate"), rs.getBigDecimal("min_quantity"),
                    rs.getInt("priority"), rs.getObject("start_date", LocalDate.class),
                    rs.getObject("end_date", LocalDate.class), rs.getInt("status"),
                    rs.getString("remark"));
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
