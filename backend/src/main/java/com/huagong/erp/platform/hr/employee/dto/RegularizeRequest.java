package com.huagong.erp.platform.hr.employee.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegularizeRequest(
        LocalDate effectiveDate,
        @Size(max = 500) String reason
) {
}
