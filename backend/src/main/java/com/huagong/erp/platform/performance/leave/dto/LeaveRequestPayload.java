package com.huagong.erp.platform.performance.leave.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record LeaveRequestPayload(
        @NotNull(message = "请假类型不能为空") Long typeId,
        @NotNull(message = "开始日期不能为空") LocalDate startDate,
        @NotNull(message = "结束日期不能为空") LocalDate endDate,
        @Pattern(regexp = "AM|PM", message = "半天类型不合法") String halfDay,
        @NotBlank(message = "请假理由不能为空") @Size(max = 500) String reason
) {
}
