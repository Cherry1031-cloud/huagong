package com.huagong.erp.platform.purchase.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;
import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("pur_order")
public class PurOrder extends BaseEntity implements EmployeeSnapshot {

    private String code;

    private Long supplierId;

    private Long companyId;

    private Long createdBy;
    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;

    private LocalDate orderDate;

    private LocalDate expectedDate;

    private String status;

    private BigDecimal totalQuantity;

    private BigDecimal totalAmount;

    private Long stockInId;

    private String stockInCode;

    private String remark;
}
