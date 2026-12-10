package com.huagong.erp.platform.sales.delivery.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;
import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("sal_delivery")
public class SalDelivery extends BaseEntity implements EmployeeSnapshot {

    private String code;

    private Long contractId;

    private Long warehouseId;

    private Long createdBy;
    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;

    private LocalDate deliveryDate;

    private String logisticsCompany;

    private String trackingNo;

    private java.time.LocalDateTime shippedAt;

    private java.time.LocalDateTime receivedAt;

    private String receiver;

    private String logisticsStatus;

    private String status;

    private BigDecimal totalQuantity;

    private BigDecimal totalAmount;

    private BigDecimal totalCost;

    private String remark;
}
