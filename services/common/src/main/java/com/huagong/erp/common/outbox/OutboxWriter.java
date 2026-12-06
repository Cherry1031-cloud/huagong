package com.huagong.erp.common.outbox;

import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.common.tenant.TenantDataSourceFactory;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;

/**
 * Persists domain events in the tenant's own schema (or the shared schema for
 * SHARED tenants). The insert participates in the caller's transaction.
 */
public class OutboxWriter {

    private static final Logger log = LoggerFactory.getLogger(OutboxWriter.class);

    private final TenantDataSourceFactory factory;
    private final IdGenerator idGenerator;
    private final JdbcTemplate jdbc;
    private final String table;

    public OutboxWriter(TenantDataSourceFactory factory, IdGenerator idGenerator,
                        JdbcTemplate jdbc) {
        this.factory = factory;
        this.idGenerator = idGenerator;
        this.jdbc = jdbc;
        this.table = factory.properties().requireServiceName() + "_outbox";
    }

    @PostConstruct
    public void ensureSharedTable() {
        JdbcTemplate shared = new JdbcTemplate(factory.sharedDataSource());
        try {
            shared.execute(ddl(table));
        } catch (RuntimeException ex) {
            log.warn("cannot create shared outbox table {}: {}", table, ex.getMessage());
        }
    }

    public long append(String aggregateType, String aggregateId, String eventType,
                       String payload) {
        TenantContext.TenantIdentity identity = TenantContext.require();
        long id = idGenerator.next();
        jdbc.update("""
                INSERT INTO `%s`
                    (id, tenant_id, isolation_mode, aggregate_type, aggregate_id, event_type,
                     payload, status, attempts, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, ?)
                """.formatted(table),
                id, identity.tenantId(), identity.isolationMode(), aggregateType, aggregateId,
                eventType, payload, LocalDateTime.now());
        return id;
    }

    public String table() {
        return table;
    }

    static String ddl(String table) {
        return "CREATE TABLE IF NOT EXISTS `" + table + "` ("
                + "id BIGINT NOT NULL,"
                + "tenant_id BIGINT NOT NULL,"
                + "isolation_mode VARCHAR(20) NOT NULL,"
                + "aggregate_type VARCHAR(64) NOT NULL,"
                + "aggregate_id VARCHAR(64) NOT NULL,"
                + "event_type VARCHAR(100) NOT NULL,"
                + "payload TEXT NOT NULL,"
                + "status VARCHAR(20) NOT NULL,"
                + "attempts INT NOT NULL DEFAULT 0,"
                + "last_error VARCHAR(1000) NULL,"
                + "created_at TIMESTAMP NOT NULL,"
                + "published_at TIMESTAMP NULL,"
                + "PRIMARY KEY (id))";
    }
}
