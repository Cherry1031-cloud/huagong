package com.huagong.erp.platform.performance.payroll.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PayrollView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String period,
        @JsonSerialize(using = ToStringSerializer.class) Long userId,
        String username,
        String realName,
        String employeeNo,
        BigDecimal baseSalary,
        BigDecimal standardDays,
        BigDecimal attendanceDays,
        BigDecimal attendanceDeduction,
        BigDecimal lateDeduction,
        Integer lateCount,
        Integer lateMinutes,
        Boolean attendanceChanged,
        BigDecimal commissionAmount,
        BigDecimal performanceCoefficient,
        BigDecimal performanceAmount,
        BigDecimal socialInsurance,
        BigDecimal housingFund,
        BigDecimal specialDeduction,
        BigDecimal incomeTax,
        BigDecimal grossAmount,
        BigDecimal bonusAmount,
        BigDecimal deductionAmount,
        BigDecimal netAmount,
        String status,
        String remark,
        LocalDateTime createdAt
) {
}
