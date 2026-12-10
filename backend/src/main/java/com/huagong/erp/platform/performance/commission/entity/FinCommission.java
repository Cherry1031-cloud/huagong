package com.huagong.erp.platform.performance.commission.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;
@Getter
@Setter
@TableName("fin_commission")
public class FinCommission extends BaseEntity implements EmployeeSnapshot {

    private Long contractId;

    private String contractCode;

    private String contractTitle;

    private Long userId;

    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;

    private BigDecimal grossProfit;

    private BigDecimal rate;

    private BigDecimal amount;

    private BigDecimal originalAmount;

    private BigDecimal reversedAmount;

    private String period;

    private String status;

    private String remark;
}
