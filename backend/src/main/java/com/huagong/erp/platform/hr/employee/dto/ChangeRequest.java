package com.huagong.erp.platform.hr.employee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ChangeRequest(
        @NotBlank(message = "异动类型不能为空") @Size(max = 20) String changeType,
        LocalDate effectiveDate,
        Long toDeptId,
        Long toPostId,
        @Size(max = 500) String reason
) {
}
