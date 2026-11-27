package com.huagong.erp.platform.performance.attendance.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record ClockStatusView(
        LocalDate date,
        boolean workday,
        String holidayName,
        boolean onCompanyNetwork,
        String networkLabel,
        String companyNetworkName,
        @JsonFormat(pattern = "HH:mm") LocalTime workStart,
        @JsonFormat(pattern = "HH:mm") LocalTime workEnd,
        Integer flexMinutes,
        boolean canClockIn,
        boolean canClockOut,
        List<ClockView> records
) {
}
