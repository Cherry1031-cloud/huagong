package com.huagong.erp.platform.recyclebin;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Optional monolith retention cleanup; disabled by default (retention-days=0). */
@Component
public class RecycleBinRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(RecycleBinRetentionJob.class);

    private final RecycleBinService service;
    private final int retentionDays;
    private final int batchSize;

    public RecycleBinRetentionJob(RecycleBinService service,
                                  @Value("${recycle-bin.retention-days:0}") int retentionDays,
                                  @Value("${recycle-bin.cleanup-batch-size:200}") int batchSize) {
        this.service = service;
        this.retentionDays = retentionDays;
        this.batchSize = batchSize;
    }

    @Scheduled(cron = "${recycle-bin.cleanup-cron:0 30 3 * * ?}")
    public void cleanup() {
        int deleted = service.cleanupExpired(retentionDays, batchSize);
        if (deleted > 0) {
            log.info("recycle bin retention purged {} rows", deleted);
        }
    }
}
