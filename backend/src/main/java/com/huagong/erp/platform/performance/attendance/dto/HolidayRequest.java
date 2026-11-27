package com.huagong.erp.platform.performance.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record HolidayRequest(
        @NotNull(message = "日期不能为空") LocalDate holidayDate,
        @NotBlank(message = "名称不能为空") @Size(max = 100) String name,
        @NotBlank(message = "类型不能为空") @Pattern(regexp = "HOLIDAY|WORKDAY", message = "类型不合法") String type
) {
}
