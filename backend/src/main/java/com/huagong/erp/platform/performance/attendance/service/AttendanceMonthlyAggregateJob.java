package com.huagong.erp.platform.performance.attendance.service;

import com.huagong.erp.common.scheduler.SchedulerLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.YearMonth;

/**
 * On the 1st of every month, rolls the previous month's daily attendance results
 * into {@code hr_attendance} so payroll and KPI evaluation see settled data.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AttendanceMonthlyAggregateJob {

    private static final String LOCK_KEY = "huagong:scheduler:attendance-monthly-aggregate";

    private final AttendanceAggregateService aggregateService;
    private final SchedulerLock schedulerLock;

    @Scheduled(cron = "${app.attendance.aggregate-cron:0 30 2 1 * ?}")
    public void aggregatePreviousMonth() {
        String period = YearMonth.now().minusMonths(1).toString();
        schedulerLock.tryRun(LOCK_KEY, Duration.ofMinutes(30), () -> {
            int count = aggregateService.aggregate(period, null);
            log.info("attendance monthly aggregate {}: {} employees", period, count);
            return count;
        });
    }
}
