package com.huagong.erp.platform.hr.employee.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ContractView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String contractNo,
        String contractType,
        LocalDate startDate,
        LocalDate endDate,
        String status,
        String remark,
        LocalDateTime createdAt
) {
}
