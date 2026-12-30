package com.huagong.erp.platform.performance.payroll.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;
import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("hr_payroll")
public class HrPayroll extends BaseEntity implements EmployeeSnapshot {

    private Long companyId;

    private String period;

    private Long userId;

    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;

    private BigDecimal baseSalary;

    private BigDecimal standardDays;

    private BigDecimal attendanceDays;

    private BigDecimal attendanceDeduction;

    private BigDecimal lateDeduction;

    private String lateDeductMode;

    private BigDecimal lateDeductAmount;

    private Integer lateDeductFreeCount;

    private BigDecimal lateDeductCap;

    private Integer lateCountSnapshot;

    private Integer lateMinutesSnapshot;

    private BigDecimal commissionAmount;

    private BigDecimal performanceCoefficient;

    private BigDecimal performanceAmount;

    private BigDecimal socialInsurance;

    private BigDecimal housingFund;

    private BigDecimal specialDeduction;

    private BigDecimal incomeTax;

    private BigDecimal grossAmount;

    private BigDecimal bonusAmount;

    private BigDecimal deductionAmount;

    private BigDecimal netAmount;

    private String status;

    private java.time.LocalDateTime paidAt;

    private String remark;
}
