package com.huagong.erp.platform.performance.attendance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record AttendanceDayView(
        LocalDate workDate,
        String dayType,
        String status,
        LocalDateTime inTime,
        LocalDateTime outTime,
        int lateMinutes,
        int earlyMinutes,
        int workMinutes,
        int overtimeMinutes,
        int missingCount,
        BigDecimal leaveDays,
        String remark,
        Integer manualOverride
) {
}
