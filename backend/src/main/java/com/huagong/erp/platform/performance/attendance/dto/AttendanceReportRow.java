package com.huagong.erp.platform.performance.attendance.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

public record AttendanceReportRow(
        @JsonSerialize(using = ToStringSerializer.class) Long userId,
        String username,
        String realName,
        String groupName,
        String shiftName,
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
