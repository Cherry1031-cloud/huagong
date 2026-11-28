package com.huagong.erp.platform.hr.employee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record EmployeeRequest(
        @NotBlank(message = "员工编号不能为空") @Size(max = 50) String employeeNo,
        @NotBlank(message = "姓名不能为空") @Size(max = 100) String name,
        @Size(max = 10) String gender,
        @Size(max = 32) String phone,
        @Size(max = 128) String email,
        @Size(max = 32) String idCard,
        Long companyId,
        Long deptId,
        Long postId,
        Long userId,
        LocalDate hireDate,
        @Size(max = 20) String status,
        @Size(max = 255) String address,
        @Size(max = 100) String emergencyContact,
        @Size(max = 32) String emergencyPhone,
        @Size(max = 500) String remark
) {
}
