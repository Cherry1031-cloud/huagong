package com.huagong.erp.crm.followup;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.crm.customer.CustomerService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class FollowUpService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;
    private final CustomerService customers;

    public FollowUpService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                           ObjectMapper json, CustomerService customers) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
        this.customers = customers;
    }

    public PageResult<FollowUpView> pageByCustomer(long customerId, FollowUpQuery query) {
        customers.assertVisible(customerId);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("customerId", customerId)
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        String where = " WHERE f.tenant_id = :tenantId AND f.customer_id = :customerId"
                + " AND f.deleted_at IS NULL";
        return page(query, where, params);
    }

    public PageResult<FollowUpView> reminders(String scope, FollowUpQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        LocalDateTime now = LocalDateTime.now();
        String where;
        switch (scope == null ? "TODAY" : scope.toUpperCase()) {
            case "OVERDUE" -> {
                where = " WHERE f.tenant_id = :tenantId AND f.deleted_at IS NULL"
                        + " AND f.next_time IS NOT NULL AND f.next_time < :now";
                params.addValue("now", now);
            }
            case "WEEK" -> {
                where = " WHERE f.tenant_id = :tenantId AND f.deleted_at IS NULL"
                        + " AND f.next_time >= :now AND f.next_time < :until";
                params.addValue("now", now);
                params.addValue("until", now.plusDays(7));
            }
            default -> {
                LocalDateTime start = LocalDate.now().atStartOfDay();
                where = " WHERE f.tenant_id = :tenantId AND f.deleted_at IS NULL"
                        + " AND f.next_time >= :start AND f.next_time < :end";
                params.addValue("start", start);
                params.addValue("end", start.plusDays(1));
            }
        }
        if (TenantContext.userId() > 0) {
            where += " AND (f.owner_id = :ownerId OR f.owner_id IS NULL)";
            params.addValue("ownerId", TenantContext.userId());
        }
        return page(query, where, params);
    }

    public WorkLogReport workLog(WorkLogQuery query) {
        LocalDate date = query.getDate() == null ? LocalDate.now() : query.getDate();
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        Long ownerId = resolveOwner(query.getOwnerId());

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("start", start)
                .addValue("end", end)
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE f.tenant_id = :tenantId AND f.deleted_at IS NULL")
                .append(" AND f.created_at >= :start AND f.created_at < :end");
        if (ownerId != null) {
            where.append(" AND f.owner_id = :ownerId");
            params.addValue("ownerId", ownerId);
        }
        if (query.getType() != null && !query.getType().isBlank()) {
            where.append(" AND f.type = :type");
            params.addValue("type", query.getType());
        }

        Map<String, Object> counts = named.queryForMap("""
                SELECT COUNT(*) AS follow_up_count,
                       COALESCE(SUM(CASE WHEN f.type = 'VISIT' THEN 1 ELSE 0 END), 0) AS visit_count,
                       COUNT(DISTINCT f.customer_id) AS customer_count,
                       COUNT(DISTINCT CASE WHEN c.intent_level = 'HIGH' THEN f.customer_id END)
                           AS high_intent_count
                FROM crm_follow_up f
                LEFT JOIN crm_customer c ON c.id = f.customer_id AND c.tenant_id = f.tenant_id
                """ + where, params);

        StringBuilder newCustomerWhere = new StringBuilder(
                " WHERE tenant_id = :tenantId AND deleted_at IS NULL")
                .append(" AND created_at >= :start AND created_at < :end");
        if (ownerId != null) {
            newCustomerWhere.append(" AND owner_id = :ownerId");
        }
        Long newCustomers = named.queryForObject(
                "SELECT COUNT(*) FROM crm_customer" + newCustomerWhere, params, Long.class);

        List<WorkLogView> records = named.query("""
                SELECT f.id, f.customer_id, f.type, f.content, f.next_time, f.owner_id,
                       f.dept_id, f.created_at, c.name AS customer_name, c.level AS customer_level,
                       c.intent_level AS customer_intent
                FROM crm_follow_up f
                LEFT JOIN crm_customer c ON c.id = f.customer_id AND c.tenant_id = f.tenant_id
                """ + where + " ORDER BY f.created_at DESC, f.id DESC"
                        + " LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new WorkLogView(
                        String.valueOf(rs.getLong("id")),
                        String.valueOf(rs.getLong("customer_id")),
                        rs.getString("customer_name"),
                        rs.getString("customer_level"),
                        rs.getString("customer_intent"),
                        rs.getString("type"),
                        rs.getString("content"),
                        rs.getObject("next_time", LocalDateTime.class),
                        rs.getObject("owner_id") == null ? null
                                : String.valueOf(rs.getLong("owner_id")),
                        null,
                        rs.getObject("dept_id") == null ? null
                                : String.valueOf(rs.getLong("dept_id")),
                        null,
                        rs.getObject("created_at", LocalDateTime.class)));

        WorkLogSummary summary = new WorkLogSummary(date,
                number(counts.get("follow_up_count")),
                number(counts.get("visit_count")),
                number(counts.get("customer_count")),
                number(counts.get("high_intent_count")),
                newCustomers == null ? 0 : newCustomers);
        return new WorkLogReport(summary,
                new PageResult<>(records, number(counts.get("follow_up_count")),
                        query.getPage(), query.getSize()));
    }

    /**
     * Team-wide work logs are limited to admin/manager roles; everyone else
     * sees only their own. The micro-service token carries roles but not the
     * department tree, so manager visibility is tenant-wide here; the monolith
     * applies the full department data scope.
     */
    private Long resolveOwner(Long requestedOwner) {
        if (TenantContext.userId() <= 0) {
            return requestedOwner;
        }
        Set<String> roles = Set.copyOf(TenantContext.require().roles());
        boolean team = roles.stream().anyMatch(role ->
                "R_SUPER".equals(role) || "R_ADMIN".equals(role) || "R_SALES_MANAGER".equals(role));
        if (team) {
            return requestedOwner;
        }
        return TenantContext.userId();
    }

    private static long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    @Transactional
    public long create(FollowUpRequest request) {
        customers.assertVisible(request.customerId());
        long id = ids.next();
        long userId = TenantContext.userId();
        jdbc.update("""
                INSERT INTO crm_follow_up
                    (id, tenant_id, customer_id, contact_id, type, content, next_time, owner_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.customerId(), request.contactId(),
                request.type(), request.content(), request.nextTime(),
                userId > 0 ? userId : null);
        event(id, "followup.created", Map.of(
                "id", String.valueOf(id), "customerId", String.valueOf(request.customerId())));
        return id;
    }

    @Transactional
    public void update(long id, FollowUpRequest request) {
        customers.assertVisible(request.customerId());
        int updated = jdbc.update("""
                UPDATE crm_follow_up SET
                    contact_id = ?, type = ?, content = ?, next_time = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.contactId(), request.type(), request.content(), request.nextTime(),
                id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("跟进记录不存在");
        }
        event(id, "followup.updated", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void delete(long id) {
        jdbc.update("""
                UPDATE crm_follow_up SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        event(id, "followup.deleted", Map.of("id", String.valueOf(id)));
    }

    private PageResult<FollowUpView> page(FollowUpQuery query, String where,
                                          MapSqlParameterSource params) {
        Long total = named.queryForObject("SELECT COUNT(*) FROM crm_follow_up f" + where,
                params, Long.class);
        List<FollowUpView> records = named.query("""
                SELECT f.*, c.name AS customer_name, ct.name AS contact_name
                FROM crm_follow_up f
                LEFT JOIN crm_customer c ON c.id = f.customer_id AND c.tenant_id = f.tenant_id
                LEFT JOIN crm_contact ct ON ct.id = f.contact_id AND ct.tenant_id = f.tenant_id
                """ + where
                        + " ORDER BY f.next_time IS NULL, f.next_time, f.id DESC"
                        + " LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new FollowUpView(
                        String.valueOf(rs.getLong("id")),
                        String.valueOf(rs.getLong("customer_id")),
                        rs.getString("customer_name"),
                        rs.getObject("contact_id") == null ? null
                                : String.valueOf(rs.getLong("contact_id")),
                        rs.getString("contact_name"),
                        rs.getString("type"),
                        rs.getString("content"),
                        rs.getObject("next_time", LocalDateTime.class),
                        rs.getObject("owner_id") == null ? null
                                : String.valueOf(rs.getLong("owner_id")),
                        rs.getObject("created_at", LocalDateTime.class)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    private void event(long id, String type, Map<?, ?> payload) {
        outbox.append("FOLLOW_UP", String.valueOf(id), type, json.writeValueAsString(payload));
    }
}
