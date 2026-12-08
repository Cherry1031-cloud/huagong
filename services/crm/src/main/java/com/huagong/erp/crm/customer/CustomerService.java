package com.huagong.erp.crm.customer;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class CustomerService {

    private static final RowMapper<CustomerView> VIEW_MAPPER = (rs, rowNum) -> new CustomerView(
            String.valueOf(rs.getLong("id")),
            rs.getString("code"),
            rs.getString("name"),
            rs.getString("short_name"),
            rs.getString("type"),
            rs.getString("category"),
            rs.getString("level"),
            rs.getString("intent_level"),
            rs.getString("source"),
            rs.getString("industry"),
            rs.getString("region"),
            nullableId(rs.getObject("owner_id")),
            nullableId(rs.getObject("dept_id")),
            nullableId(rs.getObject("company_id")),
            rs.getString("phone"),
            rs.getString("email"),
            rs.getString("tax_no"),
            rs.getString("address"),
            rs.getBigDecimal("credit_limit"),
            rs.getInt("status"),
            rs.getString("remark"),
            rs.getObject("created_at", LocalDateTime.class));

    private static final RowMapper<ContactView> CONTACT_MAPPER = (rs, rowNum) -> new ContactView(
            String.valueOf(rs.getLong("id")),
            String.valueOf(rs.getLong("customer_id")),
            rs.getString("name"),
            rs.getString("gender"),
            rs.getString("title"),
            rs.getString("phone"),
            rs.getString("mobile"),
            rs.getString("email"),
            rs.getString("wechat"),
            rs.getInt("is_primary"),
            rs.getString("remark"),
            rs.getObject("created_at", LocalDateTime.class));

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;

    public CustomerService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                           ObjectMapper json) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
    }

    public PageResult<CustomerView> page(CustomerQuery query, Long companyId) {
        long tenantId = TenantContext.tenantId();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (name LIKE :keyword OR code LIKE :keyword OR phone LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getType())) {
            where.append(" AND type = :type");
            params.addValue("type", query.getType());
        }
        if (StringUtils.hasText(query.getLevel())) {
            where.append(" AND level = :level");
            params.addValue("level", query.getLevel());
        }
        if (StringUtils.hasText(query.getIntentLevel())) {
            where.append(" AND intent_level = :intentLevel");
            params.addValue("intentLevel", query.getIntentLevel());
        }
        if (query.getStatus() != null) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.getOwnerId() != null) {
            where.append(" AND owner_id = :ownerId");
            params.addValue("ownerId", query.getOwnerId());
        }
        if (query.getDeptId() != null) {
            where.append(" AND dept_id = :deptId");
            params.addValue("deptId", query.getDeptId());
        }
        if (companyId != null) {
            where.append(" AND company_id = :companyId");
            params.addValue("companyId", companyId);
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM crm_customer" + where,
                params, Long.class);
        List<CustomerView> records = named.query("SELECT * FROM crm_customer" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, VIEW_MAPPER);
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public CustomerView view(long id) {
        return toView(require(id));
    }

    @Transactional
    public long create(CustomerRequest request, Long companyId) {
        long id = ids.next();
        long tenantId = TenantContext.tenantId();
        long userId = TenantContext.userId();
        jdbc.update("""
                INSERT INTO crm_customer
                    (id, tenant_id, company_id, code, name, short_name, type, category, level,
                     intent_level, source, industry, region, owner_id, phone, email, tax_no, address,
                     credit_limit, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, companyId, "C" + id, request.name(), request.shortName(),
                defaultText(request.type(), "COMPANY"), request.category(), request.level(),
                request.intentLevel(), request.source(), request.industry(), request.region(),
                userId > 0 ? userId : null,
                request.phone(), request.email(), request.taxNo(), request.address(),
                request.creditLimit() == null ? BigDecimal.ZERO : request.creditLimit(),
                request.status() == null ? 1 : request.status(), request.remark());
        event("CUSTOMER", id, "customer.created", Map.of(
                "id", String.valueOf(id), "name", request.name(), "code", "C" + id));
        return id;
    }

    @Transactional
    public void update(long id, CustomerRequest request) {
        require(id);
        jdbc.update("""
                UPDATE crm_customer SET
                    name = ?, short_name = ?, type = ?, category = ?, level = ?, intent_level = ?,
                    source = ?, industry = ?, region = ?, phone = ?, email = ?, tax_no = ?, address = ?,
                    credit_limit = ?, status = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.name(), request.shortName(), defaultText(request.type(), "COMPANY"),
                request.category(), request.level(), request.intentLevel(), request.source(),
                request.industry(),
                request.region(), request.phone(), request.email(), request.taxNo(),
                request.address(), request.creditLimit() == null ? BigDecimal.ZERO
                        : request.creditLimit(), request.status() == null ? 1 : request.status(),
                request.remark(), id, TenantContext.tenantId());
        event("CUSTOMER", id, "customer.updated", Map.of(
                "id", String.valueOf(id), "name", request.name()));
    }

    @Transactional
    public void delete(long id) {
        require(id);
        jdbc.update("""
                UPDATE crm_customer SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        jdbc.update("""
                UPDATE crm_contact SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE customer_id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        event("CUSTOMER", id, "customer.deleted", Map.of("id", String.valueOf(id)));
    }

    public List<ContactView> contacts(long customerId) {
        require(customerId);
        return jdbc.query("""
                SELECT * FROM crm_contact
                WHERE tenant_id = ? AND customer_id = ? AND deleted_at IS NULL
                ORDER BY is_primary DESC, id
                """, CONTACT_MAPPER, TenantContext.tenantId(), customerId);
    }

    @Transactional
    public long addContact(long customerId, ContactRequest request) {
        require(customerId);
        if (request.isPrimary() != null && request.isPrimary() == 1) {
            clearPrimary(customerId);
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO crm_contact
                    (id, tenant_id, customer_id, name, gender, title, phone, mobile, email,
                     wechat, is_primary, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), customerId, request.name(), request.gender(),
                request.title(), request.phone(), request.mobile(), request.email(),
                request.wechat(), request.isPrimary() == null ? 0 : request.isPrimary(),
                request.remark());
        event("CONTACT", id, "contact.created", Map.of(
                "id", String.valueOf(id), "customerId", String.valueOf(customerId)));
        return id;
    }

    @Transactional
    public void updateContact(long customerId, long contactId, ContactRequest request) {
        require(customerId);
        int updated = jdbc.update("""
                UPDATE crm_contact SET
                    name = ?, gender = ?, title = ?, phone = ?, mobile = ?, email = ?,
                    wechat = ?, is_primary = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND customer_id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.name(), request.gender(), request.title(), request.phone(),
                request.mobile(), request.email(), request.wechat(),
                request.isPrimary() == null ? 0 : request.isPrimary(), request.remark(),
                contactId, customerId, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("联系人不存在");
        }
        if (request.isPrimary() != null && request.isPrimary() == 1) {
            jdbc.update("""
                    UPDATE crm_contact SET is_primary = 0
                    WHERE customer_id = ? AND tenant_id = ? AND id <> ?
                    """, customerId, TenantContext.tenantId(), contactId);
        }
        event("CONTACT", contactId, "contact.updated", Map.of(
                "id", String.valueOf(contactId), "customerId", String.valueOf(customerId)));
    }

    @Transactional
    public void deleteContact(long customerId, long contactId) {
        require(customerId);
        jdbc.update("""
                UPDATE crm_contact SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND customer_id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, contactId, customerId, TenantContext.tenantId());
        event("CONTACT", contactId, "contact.deleted", Map.of("id", String.valueOf(contactId)));
    }

    public CustomerView requireVisible(long id) {
        return toView(require(id));
    }

    public void assertVisible(long id) {
        require(id);
    }

    CustomerView toView(CustomerRecord record) {
        return new CustomerView(String.valueOf(record.id()), record.code(), record.name(),
                record.shortName(), record.type(), record.category(), record.level(),
                record.intentLevel(), record.source(), record.industry(), record.region(),
                record.ownerId() == null ? null : String.valueOf(record.ownerId()),
                record.deptId() == null ? null : String.valueOf(record.deptId()),
                record.companyId() == null ? null : String.valueOf(record.companyId()),
                record.phone(), record.email(), record.taxNo(), record.address(),
                record.creditLimit(), record.status(), record.remark(), record.createdAt());
    }

    CustomerRecord require(long id) {
        List<CustomerRecord> rows = jdbc.query("""
                SELECT * FROM crm_customer
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new CustomerRecord(
                rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("short_name"), rs.getString("type"), rs.getString("category"),
                rs.getString("level"), rs.getString("intent_level"), rs.getString("source"),
                rs.getString("industry"),
                rs.getString("region"),
                rs.getObject("owner_id", Long.class), rs.getObject("dept_id", Long.class),
                rs.getObject("company_id", Long.class), rs.getString("phone"),
                rs.getString("email"), rs.getString("tax_no"), rs.getString("address"),
                rs.getBigDecimal("credit_limit"), rs.getInt("status"), rs.getString("remark"),
                rs.getObject("created_at", LocalDateTime.class)),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("客户不存在或无权访问");
        }
        return rows.get(0);
    }

    private void clearPrimary(long customerId) {
        jdbc.update("""
                UPDATE crm_contact SET is_primary = 0
                WHERE customer_id = ? AND tenant_id = ?
                """, customerId, TenantContext.tenantId());
    }

    private void event(String aggregateType, long aggregateId, String eventType, Map<?, ?> payload) {
        outbox.append(aggregateType, String.valueOf(aggregateId), eventType,
                json.writeValueAsString(payload));
    }

    private static String nullableId(Object value) {
        return value instanceof Number number ? String.valueOf(number.longValue()) : null;
    }

    private static String defaultText(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }

    public record CustomerRecord(
            long id, String code, String name, String shortName, String type, String category,
            String level, String intentLevel, String source, String industry, String region, Long ownerId,
            Long deptId, Long companyId, String phone, String email, String taxNo,
            String address, BigDecimal creditLimit, int status, String remark,
            LocalDateTime createdAt
    ) {
    }
}
