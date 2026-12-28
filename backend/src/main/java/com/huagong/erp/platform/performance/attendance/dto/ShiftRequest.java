package com.huagong.erp.platform.performance.attendance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;
import java.util.List;

public record ShiftRequest(
        @NotBlank(message = "班次名称不能为空") @Size(max = 100) String name,
        @Pattern(regexp = "FIXED|FLEX|FREE", message = "班次类型不合法") String shiftType,
        @NotNull(message = "上班时间不能为空") LocalTime workStart,
        @NotNull(message = "下班时间不能为空") LocalTime workEnd,
        List<ShiftSegment> segments,
        @Min(0) @Max(240) Integer flexStartMinutes,
        @Min(0) @Max(240) Integer flexEndMinutes,
        @Size(max = 30) String workDays,
        @Size(max = 20) String color,
        Integer status,
        Integer sort
) {
}
