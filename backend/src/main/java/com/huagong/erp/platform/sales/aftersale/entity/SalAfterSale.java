package com.huagong.erp.platform.sales.aftersale.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;
@Getter
@Setter
@TableName("sal_after_sale")
public class SalAfterSale extends BaseEntity implements EmployeeSnapshot {

    private Long companyId;
    private String ticketNo;
    private Long customerId;
    private Long contractId;
    private String type;
    private String status;

    private String inventoryStatus;
    private java.math.BigDecimal laborHours;
    private java.math.BigDecimal laborRate;
    private java.math.BigDecimal partsCost;
    private java.math.BigDecimal otherCost;
    private java.math.BigDecimal repairCost;
    private String description;
    private String resolution;
    private Long ownerId;

    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;
    private Long deptId;
}
