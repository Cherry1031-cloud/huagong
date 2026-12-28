package com.huagong.erp.platform.performance.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record GroupRequest(
        @NotBlank(message = "考勤组名称不能为空") @Size(max = 100) String name,
        Long shiftId,
        List<String> clockMethods,
        @Size(max = 1000) String wifiSsids,
        @Size(max = 2000) String wifiBssids,
        @Size(max = 1000) String allowedIpCidrs,
        List<@Valid ClockLocation> locations,
        Boolean fieldEnabled,
        Boolean fieldNeedReason,
        @Min(0) @Max(240) Integer lateGraceMinutes,
        @Min(0) @Max(240) Integer earlyGraceMinutes,
        Boolean lateDeductEnabled,
        @Pattern(regexp = "PER_TIME|PER_MINUTE", message = "迟到扣款方式不合法") String lateDeductMode,
        @DecimalMin("0") @DecimalMax("99999") BigDecimal lateDeductAmount,
        @Min(0) @Max(31) Integer lateDeductFreeCount,
        @DecimalMin("0") @DecimalMax("999999") BigDecimal lateDeductCap,
        Boolean overtimeEnabled,
        @Min(0) @Max(480) Integer overtimeThresholdMinutes,
        Boolean allowMakeup,
        Boolean isDefault,
        Integer status,
        Integer sort,
        List<Long> userIds
) {
}
