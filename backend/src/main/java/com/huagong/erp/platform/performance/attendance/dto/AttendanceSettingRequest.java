package com.huagong.erp.platform.performance.attendance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;

public record AttendanceSettingRequest(
        @NotNull(message = "上班时间不能为空") LocalTime workStart,
        @NotNull(message = "下班时间不能为空") LocalTime workEnd,
        @NotNull(message = "弹性分钟数不能为空") @Min(0) @Max(240) Integer flexMinutes,
        @Size(max = 100) String companyNetworkName,
        @Size(max = 1000) String allowedIpCidrs,
        @Size(max = 1000) String allowedSsids,
        @Size(max = 2000) String allowedBssids
) {
}
