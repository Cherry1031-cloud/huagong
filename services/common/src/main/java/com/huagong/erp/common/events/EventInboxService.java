package com.huagong.erp.common.events;

import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.ServiceTenantProperties;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Durable, idempotent inbox. The inbox row and the consumer's business
 * writes commit in one transaction; a redelivered event whose first attempt
 * rolled back is therefore processed again, while a committed event is
 * ignored.
 */
@Service
public class EventInboxService {

    private final JdbcTemplate jdbc;
    private final IdGenerator ids;
    private final ServiceTenantProperties tenantProperties;
    private final EventConsumerRegistry registry;
    private final EventCompensationService compensation;
    private final Set<String> ensured = ConcurrentHashMap.newKeySet();

    public EventInboxService(JdbcTemplate jdbc, IdGenerator ids,
                             ServiceTenantProperties tenantProperties,
                             EventConsumerRegistry registry,
                             EventCompensationService compensation) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.tenantProperties = tenantProperties;
        this.registry = registry;
        this.compensation = compensation;
    }

    @Transactional
    public boolean handle(EventEnvelope event) {
        ensureTable();
        compensation.prepare();
        long id = ids.next();
        int inserted = jdbc.update("INSERT IGNORE INTO `" + table() + "`"
                        + " (id, tenant_id, source_service, source_event_id, event_type,"
                        + " payload, status)"
                        + " VALUES (?, ?, ?, ?, ?, ?, 'RECEIVED')",
                id, TenantContext.tenantId(), event.sourceService(), event.eventId(),
                event.eventType(), event.payload());
        if (inserted == 0) {
            return false;
        }
        try {
            registry.consume(event);
        } catch (RuntimeException ex) {
            compensation.recordFailure(event, ex.getMessage());
            throw ex;
        }
        compensation.resolve(event);
        jdbc.update("UPDATE `" + table() + "`"
                        + " SET status = 'PROCESSED', processed_at = NOW(3)"
                        + " WHERE id = ? AND tenant_id = ?",
                id, TenantContext.tenantId());
        return true;
    }

    private String table() {
        return tenantProperties.requireServiceName()
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_")
                + "_event_inbox";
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
                    + " received_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),"
                    + " processed_at DATETIME(3) NULL,"
                    + " PRIMARY KEY (id),"
                    + " UNIQUE KEY uk_event_inbox"
                    + "   (tenant_id, source_service, source_event_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
                    + " COLLATE=utf8mb4_0900_ai_ci");
            ensured.add(key);
        }
    }
}
