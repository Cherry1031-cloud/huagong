package com.huagong.erp.platform.tenant.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Slf4j
@Component
@RequiredArgsConstructor
public class TenantBillingScheduler {

    private final TenantBillingService billingService;
    private final TenantAutoChargeService autoChargeService;

    @Scheduled(cron = "${app.billing.daily-cron:0 30 1 * * ?}")
    public void daily() {
        LocalDate today = LocalDate.now();
        int renewed = billingService.autoRenew(today);
        int overdue = billingService.markOverdue(today);
        if (renewed > 0 || overdue > 0) {
            log.info("tenant billing daily: auto-renewed={}, overdue-notified={}", renewed, overdue);
        }
    }

    @Scheduled(cron = "${app.payment.auto-charge-cron:0 */15 * * * *}")
    public void autoCharge() {
        int charged = autoChargeService.chargeDue();
        if (charged > 0) {
            log.info("tenant auto-charge: charged={}", charged);
        }
    }
}
