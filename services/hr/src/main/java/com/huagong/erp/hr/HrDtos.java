package com.huagong.erp.hr;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class HrDtos {

    private HrDtos() {
    }

    public record EmployeeRequest(
            @Size(max = 50) String employeeNo,
            @NotBlank @Size(max = 100) String name,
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

    public record EmployeeView(
            String id, String employeeNo, String name, String gender, String phone, String email,
            String idCard, String companyId, String deptId, String postId, String userId,
            LocalDate hireDate, String status, String address, String emergencyContact,
            String emergencyPhone, String remark
    ) {
    }

    public record ContractRequest(
            @NotBlank @Size(max = 50) String contractNo,
            @Size(max = 20) String contractType,
            LocalDate startDate,
            LocalDate endDate,
            @Size(max = 20) String status,
            @Size(max = 500) String remark
    ) {
    }

    public record ContractView(
            String id, String employeeId, String contractNo, String contractType,
            LocalDate startDate, LocalDate endDate, String status, String remark
    ) {
    }

    public record ChangeRequest(
            @NotBlank @Size(max = 20) String changeType,
            LocalDate effectiveDate,
            Long fromDeptId,
            Long toDeptId,
            Long fromPostId,
            Long toPostId,
            @Size(max = 500) String reason
    ) {
    }

    public record ChangeView(
            String id, String employeeId, String changeType, LocalDate effectiveDate,
            String fromDeptId, String toDeptId, String fromPostId, String toPostId,
            String reason, String status
    ) {
    }

    public record LeaveTypeRequest(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 50) String name,
            BigDecimal annualQuotaDays,
            Integer status,
            Integer sort
    ) {
    }

    public record LeaveTypeView(
            String id, String code, String name, BigDecimal annualQuotaDays,
            Integer status, Integer sort
    ) {
    }

    public record LeaveRequest(
            Long userId,
            @NotNull Long typeId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotNull BigDecimal days,
            @Size(max = 2) String halfDay,
            @NotBlank @Size(max = 500) String reason
    ) {
    }

    public record LeaveView(
            String id, String code, String userId, String typeId, String typeName,
            LocalDate startDate, LocalDate endDate, BigDecimal days, String halfDay,
            String reason, String status,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record AttendanceRequest(
            @NotBlank @Size(max = 7) String period,
            @NotNull Long userId,
            BigDecimal standardDays,
            BigDecimal attendanceDays,
            BigDecimal leaveDays,
            BigDecimal absentDays,
            BigDecimal overtimeHours,
            Integer lateCount,
            @Size(max = 500) String remark
    ) {
    }

    public record AttendanceView(
            String id, String period, String userId, BigDecimal standardDays,
            BigDecimal attendanceDays, BigDecimal leaveDays, BigDecimal absentDays,
            BigDecimal overtimeHours, Integer lateCount, String remark
    ) {
    }

    public record SalaryConfigRequest(
            @NotNull Long userId,
            @NotNull BigDecimal baseSalary,
            BigDecimal socialBase,
            BigDecimal socialRate,
            BigDecimal fundBase,
            BigDecimal fundRate,
            Integer status,
            @Size(max = 500) String remark
    ) {
    }

    public record SalaryConfigView(
            String id, String userId, BigDecimal baseSalary, BigDecimal socialBase,
            BigDecimal socialRate, BigDecimal fundBase, BigDecimal fundRate,
            Integer status, String remark
    ) {
    }

    public record PayrollView(
            String id, String period, String userId, BigDecimal baseSalary,
            BigDecimal standardDays, BigDecimal attendanceDays, BigDecimal attendanceDeduction,
            BigDecimal commissionAmount, BigDecimal socialInsurance, BigDecimal housingFund,
            BigDecimal incomeTax, BigDecimal grossAmount, BigDecimal bonusAmount,
            BigDecimal deductionAmount, BigDecimal netAmount, String status, String remark
    ) {
    }

    public record CommissionRuleRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull BigDecimal minProfit,
            BigDecimal maxProfit,
            @NotNull BigDecimal rate,
            Integer status,
            @Size(max = 500) String remark
    ) {
    }

    public record CommissionRuleView(
            String id, String name, BigDecimal minProfit, BigDecimal maxProfit,
            BigDecimal rate, Integer status, String remark
    ) {
    }

    public record CommissionRequest(
            @NotNull Long contractId,
            @NotBlank @Size(max = 50) String contractCode,
            @Size(max = 200) String contractTitle,
            @NotNull Long userId,
            @NotNull BigDecimal grossProfit,
            @NotBlank @Size(max = 7) String period,
            @Size(max = 500) String remark
    ) {
    }

    public record CommissionView(
            String id, String contractId, String contractCode, String contractTitle,
            String userId, BigDecimal grossProfit, BigDecimal rate, BigDecimal amount,
            String period, String status, String remark
    ) {
    }
}
