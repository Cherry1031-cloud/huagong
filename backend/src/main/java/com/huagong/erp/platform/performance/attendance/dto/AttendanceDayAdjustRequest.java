package com.huagong.erp.platform.performance.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record AttendanceDayAdjustRequest(
        @NotNull(message = "员工不能为空") Long userId,
        @NotNull(message = "日期不能为空") LocalDate workDate,
        @NotBlank @Pattern(regexp = "NORMAL|ABSENT|CLOCK|RESET", message = "调整动作不合法") String action,
        Integer slotNo,
        String inTime,
        String outTime,
        @NotBlank(message = "请填写调整原因（留痕审计）") @Size(max = 200) String reason
) {
}
