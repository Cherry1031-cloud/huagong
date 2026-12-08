package com.huagong.erp.approval;

import com.huagong.erp.common.migration.ServiceSchemaAdmin;
import com.huagong.erp.common.tenant.TenantDataSourceFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Delivers final-decision callbacks from appr_decision_callback with
 * exponential backoff. Follows OutboxRelay: SHARED rows live in the shared
 * database; SCHEMA rows live in `tenant_<id>_approval` and are discovered from
 * information_schema. At-least-once: the receiver must be idempotent.
 */
@Component
public class DecisionCallbackJob {

    private static final Logger log = LoggerFactory.getLogger(DecisionCallbackJob.class);

    private final TenantDataSourceFactory factory;
    private final ServiceSchemaAdmin admin;
    private final ApprovalDecisionNotifier notifier;
    private final DecisionCallbackMetrics metrics;
    private final int maxAttempts;
    private final int batchSize;
    private final String serviceName;

    public DecisionCallbackJob(TenantDataSourceFactory factory, ServiceSchemaAdmin admin,
                               ApprovalDecisionNotifier notifier,
                               DecisionCallbackMetrics metrics,
                               @Value("${approval.callback.max-attempts:20}") int maxAttempts,
                               @Value("${approval.callback.batch-size:50}") int batchSize) {
        this.factory = factory;
        this.admin = admin;
        this.notifier = notifier;
        this.metrics = metrics;
        this.maxAttempts = Math.max(maxAttempts, 1);
        this.batchSize = Math.min(Math.max(batchSize, 1), 200);
        this.serviceName = factory.properties().requireServiceName();
    }

    @Scheduled(fixedDelayString = "${approval.callback.retry-ms:15000}")
    public void scheduled() {
        try {
            int delivered = deliverDue();
            if (delivered > 0) {
                log.info("approval decision callbacks delivered: {}", delivered);
            }
        } catch (RuntimeException ex) {
            log.error("approval decision callback job failed: {}", ex.getMessage());
        }
    }

    /** One pass over due callbacks; also invoked directly by tests. */
    public int deliverDue() {
        int delivered = 0;
        try {
            delivered += deliver(new JdbcTemplate(factory.sharedDataSource()));
        } catch (RuntimeException ex) {
            log.warn("cannot deliver shared decision callbacks: {}", ex.getMessage());
        }
        Pattern pattern = Pattern.compile("tenant_\\d+_" + Pattern.quote(serviceName));
        for (String schema : admin.schemas()) {
            if (!pattern.matcher(schema).matches()) {
                continue;
            }
            try {
                delivered += deliver(new JdbcTemplate(factory.schemaDataSource(schema)));
            } catch (RuntimeException ex) {
                log.warn("cannot deliver decision callbacks in {}: {}", schema, ex.getMessage());
            }
        }
        refreshMetrics(pattern);
        return delivered;
    }

    private void refreshMetrics(Pattern schemaPattern) {
        long failed = 0;
        long pending = 0;
        long sending = 0;
        failed += countStatus(new JdbcTemplate(factory.sharedDataSource()), "FAILED");
        pending += countStatus(new JdbcTemplate(factory.sharedDataSource()), "PENDING");
        sending += countStatus(new JdbcTemplate(factory.sharedDataSource()), "SENDING");
        for (String schema : admin.schemas()) {
            if (!schemaPattern.matcher(schema).matches()) {
                continue;
            }
            try {
                JdbcTemplate jdbc = new JdbcTemplate(factory.schemaDataSource(schema));
                failed += countStatus(jdbc, "FAILED");
                pending += countStatus(jdbc, "PENDING");
                sending += countStatus(jdbc, "SENDING");
            } catch (RuntimeException ex) {
                log.debug("cannot count callbacks in {}: {}", schema, ex.getMessage());
            }
        }
        metrics.update(failed, pending, sending);
    }

    private long countStatus(JdbcTemplate jdbc, String status) {
        try {
            Long count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM appr_decision_callback WHERE status = ?
                    """, Long.class, status);
            return count == null ? 0 : count;
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    private int deliver(JdbcTemplate jdbc) {
        recoverStale(jdbc);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, tenant_id, instance_id, biz_type, biz_id, approved, comment,
                       payload, attempts
                FROM appr_decision_callback
                WHERE status = 'PENDING' AND next_attempt_at <= NOW(3)
                ORDER BY next_attempt_at, id
                LIMIT ?
                """, batchSize);
        int delivered = 0;
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get("id")).longValue();
            int claimed = jdbc.update("""
                    UPDATE appr_decision_callback
                    SET status = 'SENDING', attempts = attempts + 1, updated_at = NOW(3)
                    WHERE id = ? AND status = 'PENDING' AND next_attempt_at <= NOW(3)
                    """, id);
            if (claimed == 0) {
                continue;
            }
            Object bizId = row.get("biz_id");
            boolean approved = ((Number) row.get("approved")).intValue() == 1;
            boolean ok;
            try {
                ok = notifier.decision(((Number) row.get("tenant_id")).longValue(),
                        ((Number) row.get("instance_id")).longValue(),
                        (String) row.get("biz_type"),
                        bizId == null ? null : ((Number) bizId).longValue(), approved,
                        (String) row.get("comment"), (String) row.get("payload"));
            } catch (RuntimeException ex) {
                log.warn("approval decision callback threw: id={}: {}", id, ex.getMessage());
                ok = false;
            }
            int attempts = ((Number) row.get("attempts")).intValue() + 1;
            if (ok) {
                jdbc.update("""
                        UPDATE appr_decision_callback
                        SET status = 'SENT', attempts = ?, last_error = NULL,
                            updated_at = NOW(3)
                        WHERE id = ?
                        """, attempts, id);
                delivered++;
            } else {
                boolean exhausted = attempts >= maxAttempts;
                jdbc.update("""
                        UPDATE appr_decision_callback
                        SET status = ?, last_error = ?,
                            next_attempt_at = DATE_ADD(NOW(3), INTERVAL ? MINUTE),
                            updated_at = NOW(3)
                        WHERE id = ?
                        """, exhausted ? "FAILED" : "PENDING",
                        "callback failed", backoffMinutes(attempts), id);
                log.warn("approval decision callback attempt {} failed: id={} status={}",
                        attempts, id, exhausted ? "FAILED" : "PENDING");
            }
        }
        return delivered;
    }

    /** A replica that died mid-delivery leaves SENDING rows behind. */
    private void recoverStale(JdbcTemplate jdbc) {
        jdbc.update("""
                UPDATE appr_decision_callback
                SET status = 'PENDING', next_attempt_at = NOW(3), updated_at = NOW(3)
                WHERE status = 'SENDING' AND updated_at < DATE_SUB(NOW(3), INTERVAL 10 MINUTE)
                """);
    }

    private int backoffMinutes(int attempts) {
        int minutes = (int) Math.min(24 * 60L, (long) Math.pow(2, Math.min(attempts, 10)));
        return Math.max(minutes, 1);
    }
}
