package com.huagong.erp.platform.report.subscription;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

public final class ReportSubscriptionDtos {

    private ReportSubscriptionDtos() {
    }

    public record Request(
            @NotBlank @Size(max = 50) String reportCode,
            @NotBlank @Size(max = 100) String title,
            @NotBlank @Size(max = 60) String cronExpression,
            Map<String, String> params,
            Integer enabled
    ) {
    }

    public record View(
            String id, String reportCode, String title, String cronExpression,
            Map<String, String> params, String ownerName, int enabled, String lastRunAt
    ) {
    }
}
