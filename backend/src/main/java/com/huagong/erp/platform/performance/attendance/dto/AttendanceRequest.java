package com.huagong.erp.platform.performance.attendance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AttendanceRequest(
        @NotNull(message = "员工不能为空") Long userId,
        @NotBlank(message = "考勤月份不能为空")
        @Pattern(regexp = "\\d{4}-\\d{2}", message = "月份格式应为 YYYY-MM")
        String period,
        @DecimalMin(value = "0.00", message = "应出勤天数不能为负")
        BigDecimal standardDays,
        @DecimalMin(value = "0.00", message = "实际出勤天数不能为负")
        BigDecimal attendanceDays,
        @DecimalMin(value = "0.00", message = "请假天数不能为负")
        BigDecimal leaveDays,
        @DecimalMin(value = "0.00", message = "缺勤天数不能为负")
        BigDecimal absentDays,
        @DecimalMin(value = "0.00", message = "加班小时不能为负")
        BigDecimal overtimeHours,
        Integer lateCount,
        @Size(max = 500) String remark
) {
}
