package com.huagong.erp.platform.tenant.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DunningScheduler {

    private final DunningNotifier notifier;

    @Scheduled(cron = "${app.billing.dunning-cron:0 * * * * *}")
    public void dispatch() {
        int sent = notifier.dispatchDue();
        if (sent > 0) {
            log.info("dunning dispatcher sent {} message(s)", sent);
        }
    }
}
