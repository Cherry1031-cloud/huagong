package com.huagong.erp.platform.crm.customer.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;
@Getter
@Setter
@TableName("crm_customer")
public class CrmCustomer extends BaseEntity implements EmployeeSnapshot {

    private String code;

    private String name;

    private String shortName;

    private String type;

    private String category;

    private String level;

    private String intentLevel;

    private String source;

    private String industry;

    private String region;

    private Long ownerId;

    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;

    private String poolStatus;

    private java.time.LocalDateTime poolAt;

    private String poolReason;

    private Long deptId;

    private Long companyId;

    private String phone;

    private String email;

    private String taxNo;

    private String address;

    private BigDecimal creditLimit;

    private Integer status;

    private String remark;
}
