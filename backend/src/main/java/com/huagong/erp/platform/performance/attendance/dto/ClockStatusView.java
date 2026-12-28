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
        List<ClockView> records,
        String groupName,
        String shiftName,
        String shiftType,
        List<SegmentView> segments,
        NextPunchView nextPunch,
        boolean canPunch,
        String punchHint,
        boolean locationMatched,
        String locationLabel,
        List<ClockLocation> locations,
        boolean fieldEnabled,
        boolean fieldNeedReason,
        boolean allowMakeup,
        boolean freeClock,
        String todayStatus,
        int lateMinutes,
        int earlyMinutes,
        int missingCount,
        int overtimeMinutes
) {
}
