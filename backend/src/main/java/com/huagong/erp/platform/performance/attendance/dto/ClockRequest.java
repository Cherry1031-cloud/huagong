package com.huagong.erp.platform.performance.attendance.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ClockRequest(
        @NotBlank(message = "打卡类型不能为空")
        @Pattern(regexp = "IN|OUT", message = "打卡类型不合法") String clockType,
        @Size(max = 500) String reason,
        @Size(max = 100) String wifiSsid,
        @Size(max = 64) String wifiBssid,
        Integer slotNo,
        @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @Size(max = 255) String address,
        @Size(max = 100) String device
) {
}
