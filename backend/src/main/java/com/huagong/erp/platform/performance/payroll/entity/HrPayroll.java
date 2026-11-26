package com.huagong.erp.platform.performance.payroll.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("hr_payroll")
public class HrPayroll extends BaseEntity {

    private String period;

    private Long userId;

    private BigDecimal baseSalary;

    private BigDecimal commissionAmount;

    private BigDecimal bonusAmount;

    private BigDecimal deductionAmount;

    private BigDecimal netAmount;

    private String status;

    private String remark;
}
