package com.huagong.erp.platform.performance.attendance.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AttendanceView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String period,
        @JsonSerialize(using = ToStringSerializer.class) Long userId,
        String username,
        String realName,
        BigDecimal standardDays,
        BigDecimal attendanceDays,
        BigDecimal leaveDays,
        BigDecimal absentDays,
        BigDecimal overtimeHours,
        Integer lateCount,
        String remark,
        LocalDateTime createdAt
) {
}
