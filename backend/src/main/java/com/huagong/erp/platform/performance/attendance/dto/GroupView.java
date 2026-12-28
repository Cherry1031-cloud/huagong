package com.huagong.erp.platform.performance.attendance.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record GroupView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        @JsonSerialize(using = ToStringSerializer.class) Long shiftId,
        String shiftName,
        List<String> clockMethods,
        String wifiSsids,
        String wifiBssids,
        String allowedIpCidrs,
        List<ClockLocation> locations,
        Boolean fieldEnabled,
        Boolean fieldNeedReason,
        Integer lateGraceMinutes,
        Integer earlyGraceMinutes,
        Boolean lateDeductEnabled,
        String lateDeductMode,
        BigDecimal lateDeductAmount,
        Integer lateDeductFreeCount,
        BigDecimal lateDeductCap,
        Boolean overtimeEnabled,
        Integer overtimeThresholdMinutes,
        Boolean allowMakeup,
        Boolean isDefault,
        Integer status,
        Integer sort,
        @JsonSerialize(contentUsing = ToStringSerializer.class) List<Long> userIds,
        int memberCount,
        LocalDateTime createdAt
) {
}
