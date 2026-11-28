package com.huagong.erp.platform.hr.employee.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ChangeView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String changeType,
        LocalDate effectiveDate,
        @JsonSerialize(using = ToStringSerializer.class) Long fromDeptId,
        @JsonSerialize(using = ToStringSerializer.class) Long toDeptId,
        @JsonSerialize(using = ToStringSerializer.class) Long fromPostId,
        @JsonSerialize(using = ToStringSerializer.class) Long toPostId,
        String reason,
        String status,
        LocalDateTime createdAt
) {
}
