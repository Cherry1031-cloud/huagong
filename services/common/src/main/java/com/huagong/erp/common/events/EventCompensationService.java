package com.huagong.erp.common.events;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.ServiceTenantProperties;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Operations queue for events a consumer could not apply (stock shortage,
 * missing master data, ...). Failure rows are written in a new transaction so
 * they survive the inbox rollback.
 */
@Service
public class EventCompensationService {

    private final JdbcTemplate jdbc;
    private final IdGenerator ids;
    private final ServiceTenantProperties tenantProperties;
    private final Set<String> ensured = ConcurrentHashMap.newKeySet();

    public EventCompensationService(JdbcTemplate jdbc, IdGenerator ids,
                                    ServiceTenantProperties tenantProperties) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.tenantProperties = tenantProperties;
    }

    /** Ensures the table before the inbox transaction writes anything. */
    public void prepare() {
        ensureTable();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(EventEnvelope event, String error) {
        ensureTable();
        jdbc.update("INSERT INTO `" + table() + "`"
                        + " (id, tenant_id, source_service, source_event_id, event_type,"
                        + " payload, status, attempts, last_error)"
                        + " VALUES (?, ?, ?, ?, ?, ?, 'OPEN', 1, ?)"
                        + " ON DUPLICATE KEY UPDATE attempts = attempts + 1,"
                        + " last_error = ?, status = 'OPEN', updated_at = NOW(3)",
                ids.next(), TenantContext.tenantId(), event.sourceService(),
                event.eventId(), event.eventType(), event.payload(), truncate(error),
                truncate(error));
    }

    @Transactional
    public void resolve(EventEnvelope event) {
        ensureTable();
        jdbc.update("UPDATE `" + table() + "` SET status = 'RESOLVED', updated_at = NOW(3)"
                        + " WHERE tenant_id = ? AND source_service = ? AND source_event_id = ?"
                        + " AND status = 'OPEN'",
                TenantContext.tenantId(), event.sourceService(), event.eventId());
    }

    @Transactional
    public boolean resolveManual(long id) {
        ensureTable();
        return jdbc.update("UPDATE `" + table() + "`"
                        + " SET status = 'RESOLVED', updated_at = NOW(3)"
                        + " WHERE id = ? AND tenant_id = ? AND status = 'OPEN'",
                id, TenantContext.tenantId()) > 0;
    }

    public PageResult<EventCompensationView> list(String status, int page, int size) {
        ensureTable();
        int safeSize = Math.min(Math.max(size, 1), 200);
        int offset = (Math.max(page, 1) - 1) * safeSize;
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new java.util.ArrayList<>();
        args.add(TenantContext.tenantId());
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase(Locale.ROOT));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM `" + table() + "`" + where,
                Long.class, args.toArray());
        List<Object> pageArgs = new java.util.ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add(offset);
        List<EventCompensationView> records = jdbc.query(
                "SELECT * FROM `" + table() + "`" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> new EventCompensationView(
                        String.valueOf(rs.getLong("id")), rs.getString("source_service"),
                        String.valueOf(rs.getLong("source_event_id")),
                        rs.getString("event_type"), rs.getString("status"),
                        rs.getInt("attempts"), rs.getString("last_error"),
                        rs.getObject("created_at", LocalDateTime.class),
                        rs.getObject("updated_at", LocalDateTime.class)),
                pageArgs.toArray());
        return new PageResult<>(records, total == null ? 0 : total,
                Math.max(page, 1), safeSize);
    }

    public String table() {
        return tenantProperties.requireServiceName()
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_")
                + "_event_compensation";
    }

    private void ensureTable() {
        String table = table();
        TenantContext.TenantIdentity identity = TenantContext.require();
        String scope = identity.isSchema()
                ? tenantProperties.schemaName(identity.tenantId()) : "shared";
        String key = table + "@" + scope;
        if (ensured.contains(key)) {
            return;
        }
        synchronized (ensured) {
            if (ensured.contains(key)) {
                return;
            }
            jdbc.execute("CREATE TABLE IF NOT EXISTS `" + table + "` ("
                    + " id BIGINT NOT NULL,"
                    + " tenant_id BIGINT NOT NULL,"
                    + " source_service VARCHAR(50) NOT NULL,"
                    + " source_event_id BIGINT NOT NULL,"
                    + " event_type VARCHAR(100) NOT NULL,"
                    + " payload TEXT NOT NULL,"
                    + " status VARCHAR(20) NOT NULL,"
                    + " attempts INT NOT NULL DEFAULT 0,"
                    + " last_error VARCHAR(1000) NULL,"
                    + " created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),"
                    + " updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)"
                    + "   ON UPDATE CURRENT_TIMESTAMP(3),"
                    + " PRIMARY KEY (id),"
                    + " UNIQUE KEY uk_event_compensation"
                    + "   (tenant_id, source_service, source_event_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
                    + " COLLATE=utf8mb4_0900_ai_ci");
            ensured.add(key);
        }
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }

    public record EventCompensationView(
            String id, String sourceService, String sourceEventId, String eventType,
            String status, int attempts, String lastError,
            LocalDateTime createdAt, LocalDateTime updatedAt
    ) {
    }
}
