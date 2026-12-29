package com.huagong.erp.platform.performance.attendance.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record AttendanceApplyView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long userId,
        String username,
        String realName,
        String applyType,
        LocalDate applyDate,
        LocalDateTime startTime,
        LocalDateTime endTime,
        Integer slotNo,
        String clockType,
        BigDecimal duration,
        String reason,
        String status,
        @JsonSerialize(using = ToStringSerializer.class) Long approvalInstanceId,
        String remark,
        LocalDateTime createdAt,
        boolean canApprove
) {
}
