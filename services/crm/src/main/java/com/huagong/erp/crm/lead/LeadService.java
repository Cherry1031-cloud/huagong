package com.huagong.erp.crm.lead;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.crm.customer.CustomerRequest;
import com.huagong.erp.crm.customer.CustomerService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class LeadService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;
    private final CustomerService customers;

    public LeadService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                       ObjectMapper json, CustomerService customers) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
        this.customers = customers;
    }

    public PageResult<LeadView> page(LeadQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE l.tenant_id = :tenantId"
                + " AND l.deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (l.name LIKE :keyword OR l.contact LIKE :keyword"
                    + " OR l.phone LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND l.status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.getOwnerId() != null) {
            where.append(" AND l.owner_id = :ownerId");
            params.addValue("ownerId", query.getOwnerId());
        }
        if (query.getCompanyId() != null) {
            where.append(" AND l.company_id = :companyId");
            params.addValue("companyId", query.getCompanyId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM crm_lead l" + where,
                params, Long.class);
        List<LeadView> records = named.query("SELECT l.* FROM crm_lead l" + where
                        + " ORDER BY l.created_at DESC, l.id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new LeadView(
                        String.valueOf(rs.getLong("id")),
                        nullableId(rs.getObject("company_id")),
                        rs.getString("name"),
                        rs.getString("contact"),
                        rs.getString("phone"),
                        rs.getString("email"),
                        rs.getString("source"),
                        rs.getString("status"),
                        nullableId(rs.getObject("owner_id")),
                        rs.getObject("next_follow_time", LocalDateTime.class),
                        nullableId(rs.getObject("converted_customer_id")),
                        rs.getString("remark"),
                        rs.getObject("created_at", LocalDateTime.class)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public LeadView view(long id) {
        return toView(require(id));
    }

    @Transactional
    public long create(LeadRequest request, Long companyId) {
        long id = ids.next();
        long userId = TenantContext.userId();
        jdbc.update("""
                INSERT INTO crm_lead
                    (id, tenant_id, company_id, name, contact, phone, email, source, status,
                     owner_id, next_follow_time, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), companyId, request.name(), request.contact(),
                request.phone(), request.email(), request.source(),
                StringUtils.hasText(request.status()) ? request.status() : "NEW",
                userId > 0 ? userId : null, request.nextFollowTime(), request.remark());
        event(id, "lead.created", Map.of("id", String.valueOf(id), "name", request.name()));
        return id;
    }

    @Transactional
    public void update(long id, LeadRequest request) {
        require(id);
        jdbc.update("""
                UPDATE crm_lead SET
                    name = ?, contact = ?, phone = ?, email = ?, source = ?, status = ?,
                    next_follow_time = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.name(), request.contact(), request.phone(), request.email(),
                request.source(), StringUtils.hasText(request.status()) ? request.status() : "NEW",
                request.nextFollowTime(), request.remark(), id, TenantContext.tenantId());
        event(id, "lead.updated", Map.of("id", String.valueOf(id), "name", request.name()));
    }

    @Transactional
    public void delete(long id) {
        require(id);
        jdbc.update("""
                UPDATE crm_lead SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        event(id, "lead.deleted", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public long convert(long id) {
        LeadRecord lead = require(id);
        if (lead.convertedCustomerId() != null) {
            throw BizException.conflict("线索已转换");
        }
        CustomerRequest request = new CustomerRequest(lead.name(), null, "COMPANY", null, null, null,
                lead.source(), null, null, lead.phone(), lead.email(), null, null,
                null, 1, "由线索转换");
        long customerId = customers.create(request, lead.companyId());
        jdbc.update("""
                UPDATE crm_lead SET status = 'CONVERTED', converted_customer_id = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, customerId, id, TenantContext.tenantId());
        event(id, "lead.converted", Map.of(
                "id", String.valueOf(id), "customerId", String.valueOf(customerId)));
        return customerId;
    }

    private LeadRecord require(long id) {
        List<LeadRecord> rows = jdbc.query("""
                SELECT * FROM crm_lead
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new LeadRecord(
                rs.getLong("id"),
                rs.getObject("company_id", Long.class),
                rs.getString("name"), rs.getString("contact"), rs.getString("phone"),
                rs.getString("email"), rs.getString("source"), rs.getString("status"),
                rs.getObject("owner_id", Long.class),
                rs.getObject("next_follow_time", LocalDateTime.class),
                rs.getObject("converted_customer_id", Long.class),
                rs.getString("remark"),
                rs.getObject("created_at", LocalDateTime.class)),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("线索不存在");
        }
        return rows.get(0);
    }

    private LeadView toView(LeadRecord row) {
        return new LeadView(String.valueOf(row.id()),
                row.companyId() == null ? null : String.valueOf(row.companyId()),
                row.name(), row.contact(), row.phone(), row.email(), row.source(), row.status(),
                row.ownerId() == null ? null : String.valueOf(row.ownerId()),
                row.nextFollowTime(),
                row.convertedCustomerId() == null ? null : String.valueOf(row.convertedCustomerId()),
                row.remark(), row.createdAt());
    }

    private void event(long id, String type, Map<?, ?> payload) {
        outbox.append("LEAD", String.valueOf(id), type, json.writeValueAsString(payload));
    }

    private static String nullableId(Object value) {
        return value instanceof Number number ? String.valueOf(number.longValue()) : null;
    }

    private record LeadRecord(
            long id, Long companyId, String name, String contact, String phone, String email,
            String source, String status, Long ownerId, LocalDateTime nextFollowTime,
            Long convertedCustomerId, String remark, LocalDateTime createdAt
    ) {
    }
}
