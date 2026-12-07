package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** Deletes session audit rows older than the configured retention period. */
@Component
public class SessionAuditCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(SessionAuditCleanupJob.class);

    private final SessionAuditService audit;
    private final int retentionDays;

    public SessionAuditCleanupJob(
            SessionAuditService audit,
            @Value("${identity.session-audit.retention-days:90}") int retentionDays) {
        this.audit = audit;
        this.retentionDays = retentionDays;
    }

    @Scheduled(cron = "${identity.session-audit.cleanup-cron:0 30 3 * * *}")
    public void cleanup() {
        if (retentionDays <= 0) {
            return;
        }
        int deleted = audit.deleteBefore(LocalDateTime.now().minusDays(retentionDays));
        if (deleted > 0) {
            log.info("deleted {} session audit rows older than {} days",
                    deleted, retentionDays);
        }
    }
}
