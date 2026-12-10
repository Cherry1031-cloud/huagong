package com.huagong.erp.platform.hr.employee.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record EmployeeView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String employeeNo,
        String name,
        String gender,
        String phone,
        String email,
        String idCard,
        @JsonSerialize(using = ToStringSerializer.class) Long companyId,
        String companyName,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        String deptName,
        @JsonSerialize(using = ToStringSerializer.class) Long postId,
        String postName,
        @JsonSerialize(using = ToStringSerializer.class) Long userId,
        String userName,
        LocalDate hireDate,
        String status,
        String address,
        String emergencyContact,
        String emergencyPhone,
        String remark,
        LocalDateTime createdAt
) {
}
