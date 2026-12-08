package com.huagong.erp.approval;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/** Cached callback queue gauges refreshed by the delivery job. */
@Component
public class DecisionCallbackMetrics {

    private final AtomicLong failed = new AtomicLong();
    private final AtomicLong pending = new AtomicLong();
    private final AtomicLong sending = new AtomicLong();

    public DecisionCallbackMetrics(MeterRegistry registry) {
        Gauge.builder("approval_callback_failed", failed, AtomicLong::get)
                .description("Failed approval decision callbacks awaiting manual replay")
                .register(registry);
        Gauge.builder("approval_callback_pending", pending, AtomicLong::get)
                .description("Pending approval decision callbacks")
                .register(registry);
        Gauge.builder("approval_callback_sending", sending, AtomicLong::get)
                .description("In-flight approval decision callbacks")
                .register(registry);
    }

    public void update(long failedCount, long pendingCount, long sendingCount) {
        failed.set(failedCount);
        pending.set(pendingCount);
        sending.set(sendingCount);
    }
}
