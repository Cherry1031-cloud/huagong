package com.huagong.erp.approval;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DecisionCallbackMetricsTest {

    @Test
    void gaugesExposeLatestCallbackCounts() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        DecisionCallbackMetrics metrics = new DecisionCallbackMetrics(registry);

        metrics.update(2, 5, 1);

        assertThat(registry.get("approval_callback_failed").gauge().value())
                .isEqualTo(2);
        assertThat(registry.get("approval_callback_pending").gauge().value())
                .isEqualTo(5);
        assertThat(registry.get("approval_callback_sending").gauge().value())
                .isEqualTo(1);
    }
}
