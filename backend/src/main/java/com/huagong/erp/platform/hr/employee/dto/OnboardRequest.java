package com.huagong.erp.platform.hr.employee.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record OnboardRequest(
        LocalDate hireDate,
        Long deptId,
        Long postId,
        @Size(max = 500) String reason
) {
}
