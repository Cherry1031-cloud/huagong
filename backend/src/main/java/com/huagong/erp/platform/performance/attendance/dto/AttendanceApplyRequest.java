package com.huagong.erp.platform.performance.attendance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record AttendanceApplyRequest(
        @NotBlank(message = "申请类型不能为空")
        @Pattern(regexp = "MAKEUP|OVERTIME|OUTING|TRIP", message = "申请类型不合法") String applyType,
        @NotNull(message = "申请日期不能为空") LocalDate applyDate,
        LocalDateTime startTime,
        LocalDateTime endTime,
        Integer slotNo,
        @Pattern(regexp = "IN|OUT", message = "补卡类型不合法") String clockType,
        @DecimalMin("0") BigDecimal duration,
        @NotBlank(message = "申请理由不能为空") @Size(max = 500) String reason
) {
}
