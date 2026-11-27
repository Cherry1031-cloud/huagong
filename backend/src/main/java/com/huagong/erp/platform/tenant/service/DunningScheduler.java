package com.huagong.erp.platform.tenant.service;

import com.huagong.erp.common.scheduler.SchedulerLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class DunningScheduler {

    private static final String LOCK_KEY = "huagong:scheduler:dunning-dispatch";

    private final DunningNotifier notifier;
    private final SchedulerLock schedulerLock;

    @Scheduled(cron = "${app.billing.dunning-cron:0 * * * * *}")
    public void dispatch() {
        schedulerLock.tryRun(LOCK_KEY, Duration.ofMinutes(10), () -> {
            int sent = notifier.dispatchDue();
            if (sent > 0) {
                log.info("dunning dispatcher sent {} message(s)", sent);
            }
            return sent;
        });
    }
}
