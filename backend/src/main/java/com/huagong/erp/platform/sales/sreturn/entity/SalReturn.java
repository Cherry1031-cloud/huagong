package com.huagong.erp.platform.sales.sreturn.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;
import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("sal_return")
public class SalReturn extends BaseEntity implements EmployeeSnapshot {

    private String code;

    private Long customerId;

    private Long contractId;

    private Long warehouseId;

    private Long createdBy;
    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;

    private LocalDate returnDate;

    private String status;

    private BigDecimal totalQuantity;

    private BigDecimal totalAmount;

    private String reason;

    private String remark;
}
