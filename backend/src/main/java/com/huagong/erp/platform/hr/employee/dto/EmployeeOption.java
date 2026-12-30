package com.huagong.erp.platform.hr.employee.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/**
 * Minimal employee projection for filter dropdowns (no HR management permission required).
 */
public record EmployeeOption(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        String employeeNo,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId
) {
}
