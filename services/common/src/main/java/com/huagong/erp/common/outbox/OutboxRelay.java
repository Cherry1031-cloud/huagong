package com.huagong.erp.common.outbox;

import com.huagong.erp.common.migration.ServiceSchemaAdmin;
import com.huagong.erp.common.tenant.TenantDataSourceFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Publishes pending outbox rows. SHARED rows live in the shared schema;
 * SCHEMA rows live in `tenant_<id>_<service>` and are discovered from
 * information_schema. The sink defaults to logging until a message queue is
 * available.
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final TenantDataSourceFactory factory;
    private final OutboxWriter writer;
    private final OutboxSink sink;
    private final OutboxProperties properties;
    private final ServiceSchemaAdmin admin;
    private final String serviceName;

    public OutboxRelay(TenantDataSourceFactory factory, OutboxWriter writer, OutboxSink sink,
                       OutboxProperties properties, ServiceSchemaAdmin admin) {
        this.factory = factory;
        this.writer = writer;
        this.sink = sink;
        this.properties = properties;
        this.admin = admin;
        this.serviceName = factory.properties().requireServiceName();
    }

    @Scheduled(fixedDelayString = "${service.outbox.relay-delay-ms:5000}")
    public void scheduledRelay() {
        if (!properties.enabled()) {
            return;
        }
        try {
            relayOnce();
        } catch (RuntimeException ex) {
            log.warn("outbox relay failed: {}", ex.getMessage());
        }
    }

    public int relayOnce() {
        int published = relay(new JdbcTemplate(factory.sharedDataSource()));
        if (properties.pollSchemaTenants()) {
            Pattern pattern = Pattern.compile("tenant_\\d+_" + Pattern.quote(serviceName));
            for (String schema : admin.schemas()) {
                if (!pattern.matcher(schema).matches()) {
                    continue;
                }
                try {
                    published += relay(new JdbcTemplate(factory.schemaDataSource(schema)));
                } catch (RuntimeException ex) {
                    log.debug("cannot relay outbox in {}: {}", schema, ex.getMessage());
                }
            }
        }
        return published;
    }

    private int relay(JdbcTemplate jdbc) {
        List<OutboxEvent> events;
        try {
            events = jdbc.query("""
                    SELECT id, tenant_id, isolation_mode, aggregate_type, aggregate_id,
                           event_type, payload, status, attempts, last_error,
                           created_at, published_at
                    FROM `%s`
                    WHERE status = 'PENDING'
                    ORDER BY id
                    LIMIT %d
                    """.formatted(writer.table(), properties.batchSize()),
                    (rs, rowNum) -> new OutboxEvent(
                            rs.getLong("id"),
                            rs.getLong("tenant_id"),
                            rs.getString("isolation_mode"),
                            rs.getString("aggregate_type"),
                            rs.getString("aggregate_id"),
                            rs.getString("event_type"),
                            rs.getString("payload"),
                            rs.getString("status"),
                            rs.getInt("attempts"),
                            rs.getString("last_error"),
                            toLocal(rs.getTimestamp("created_at")),
                            toLocal(rs.getTimestamp("published_at"))));
        } catch (RuntimeException ex) {
            return 0;
        }
        int published = 0;
        for (OutboxEvent event : events) {
            // Claim the row so multiple service replicas do not publish twice.
            int claimed = jdbc.update("UPDATE `" + writer.table()
                            + "` SET status = 'PUBLISHING', attempts = attempts + 1"
                            + " WHERE id = ? AND status = 'PENDING'",
                    event.id());
            if (claimed == 0) {
                continue;
            }
            try {
                sink.publish(event);
                jdbc.update("UPDATE `" + writer.table()
                                + "` SET status = 'PUBLISHED', published_at = ?, last_error = NULL"
                                + " WHERE id = ?",
                        LocalDateTime.now(), event.id());
                published++;
            } catch (RuntimeException ex) {
                int attempts = event.attempts() + 1;
                jdbc.update("UPDATE `" + writer.table()
                                + "` SET last_error = ?, status = ? WHERE id = ?",
                        truncate(ex.getMessage()),
                        attempts >= properties.maxAttempts() ? "FAILED" : "PENDING",
                        event.id());
            }
        }
        return published;
    }

    private static LocalDateTime toLocal(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }
}
