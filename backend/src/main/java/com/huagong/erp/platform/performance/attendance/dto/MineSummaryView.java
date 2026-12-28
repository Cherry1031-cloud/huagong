package com.huagong.erp.platform.performance.attendance.dto;

import java.math.BigDecimal;

public record MineSummaryView(
        String month,
        int shouldDays,
        BigDecimal actualDays,
        int lateCount,
        int lateMinutes,
        int earlyCount,
        int earlyMinutes,
        int missingCount,
        int absentDays,
        BigDecimal leaveDays,
        BigDecimal overtimeHours
) {
}
