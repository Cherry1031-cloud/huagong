package com.huagong.erp.platform.sales.contract.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;
@Getter
@Setter
@TableName("sal_contract")
public class SalContract extends BaseEntity implements EmployeeSnapshot {

    private String code;

    private Long customerId;

    private String title;

    private String type;

    private String status;

    private LocalDate signDate;

    private LocalDate startDate;

    private LocalDate endDate;

    private Long ownerId;

    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;

    private Long deptId;

    private Long companyId;

    private String currency;

    private BigDecimal exchangeRate;

    private BigDecimal taxRate;

    private BigDecimal amountExclTax;

    private BigDecimal taxAmount;

    private BigDecimal amountInclTax;

    private BigDecimal discountAmount;

    private BigDecimal freightAmount;

    private BigDecimal totalAmount;

    private BigDecimal baseTotalAmount;

    private BigDecimal costAmount;

    private BigDecimal deliveredCostAmount;

    private BigDecimal grossProfit;

    private BigDecimal baseGrossProfit;

    private String paymentTerms;

    private String deliveryAddress;

    private LocalDate deliveryDate;

    private String remark;
}
