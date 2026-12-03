package com.huagong.erp.identity.tenant;

import java.util.List;

public record TenantUpgradeResult(
        String code,
        String status,
        String fromVersion,
        String toVersion,
        int pendingBefore,
        int applied,
        String message
) {

    public static final String UPGRADED = "UPGRADED";
    public static final String SKIPPED = "SKIPPED";
    public static final String FAILED = "FAILED";

    public record Run(int total, int upgraded, int skipped, int failed,
                      List<TenantUpgradeResult> results) {
    }
}
