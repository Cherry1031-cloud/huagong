package com.huagong.erp.platform.performance.attendance.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;

public record AttendanceSettingView(
        @JsonFormat(pattern = "HH:mm") LocalTime workStart,
        @JsonFormat(pattern = "HH:mm") LocalTime workEnd,
        Integer flexMinutes,
        String companyNetworkName,
        String allowedIpCidrs,
        String allowedSsids,
        String allowedBssids
) {
}
