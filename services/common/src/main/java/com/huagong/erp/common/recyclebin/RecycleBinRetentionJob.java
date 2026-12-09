package com.huagong.erp.common.recyclebin;

import com.huagong.erp.common.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Optional retention cleanup. Disabled by default (retention-days=0) because
 * purge is destructive; enable only after operators confirm the policy.
 */
@Component
public class RecycleBinRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(RecycleBinRetentionJob.class);

    private final JdbcTemplate jdbc;
    private final RecycleBinRegistry registry;
    private final RecycleBinService service;
    private final int retentionDays;
    private final int batchSize;

    public RecycleBinRetentionJob(JdbcTemplate jdbc, RecycleBinRegistry registry,
                                  RecycleBinService service,
                                  @Value("${recycle-bin.retention-days:0}") int retentionDays,
                                  @Value("${recycle-bin.cleanup-batch-size:200}") int batchSize) {
        this.jdbc = jdbc;
        this.registry = registry;
        this.service = service;
        this.retentionDays = retentionDays;
        this.batchSize = Math.min(Math.max(batchSize, 1), 1000);
    }

    @Scheduled(cron = "${recycle-bin.cleanup-cron:0 30 3 * * ?}")
    public void cleanup() {
        if (retentionDays <= 0) {
            return;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retentionDays);
        for (RecycleBinEntity entity : registry.all()) {
            List<Long> tenants = jdbc.queryForList("SELECT DISTINCT tenant_id FROM `"
                            + entity.table() + "` WHERE deleted_at IS NOT NULL AND deleted_at < ?",
                    Long.class, cutoff);
            for (Long tenantId : tenants) {
                TenantContext.set(new TenantContext.TenantIdentity(
                        tenantId, "", TenantContext.SHARED, 0L, List.of()));
                try {
                    List<Long> ids = jdbc.queryForList("SELECT id FROM `" + entity.table() + "`"
                                    + " WHERE tenant_id = ? AND deleted_at IS NOT NULL"
                                    + " AND deleted_at < ? ORDER BY deleted_at LIMIT ?",
                            Long.class, tenantId, cutoff, batchSize);
                    for (Long id : ids) {
                        try {
                            service.purge(entity.key(), id);
                        } catch (RuntimeException ex) {
                            log.warn("recycle bin retention purge failed: {}#{}",
                                    entity.key(), id, ex);
                        }
                    }
                    if (!ids.isEmpty()) {
                        log.info("recycle bin retention purged {} rows from {} tenant {}",
                                ids.size(), entity.table(), tenantId);
                    }
                } finally {
                    TenantContext.clear();
                }
            }
        }
    }
}
