package com.huagong.erp.platform.performance.attendance.service;

import com.huagong.erp.common.scheduler.SchedulerLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;

/** Nightly attendance settlement: evaluates yesterday for every active employee. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AttendanceSettleJob {

    private static final String LOCK_KEY = "huagong:scheduler:attendance-settle";

    private final AttendanceDayService dayService;
    private final SchedulerLock schedulerLock;

    @Scheduled(cron = "${app.attendance.settle-cron:0 10 1 * * ?}")
    public void settleYesterday() {
        LocalDate date = LocalDate.now().minusDays(1);
        schedulerLock.tryRun(LOCK_KEY, Duration.ofMinutes(30), () -> {
            int count = dayService.settleAll(date);
            log.info("attendance settle {}: {} employees", date, count);
            return count;
        });
    }
}
