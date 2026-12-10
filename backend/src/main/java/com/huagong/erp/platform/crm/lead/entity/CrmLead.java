package com.huagong.erp.platform.crm.lead.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;
@Getter
@Setter
@TableName("crm_lead")
public class CrmLead extends BaseEntity implements EmployeeSnapshot {

    private Long companyId;
    private String name;
    private String contact;
    private String phone;
    private String email;
    private String source;
    private String status;
    private Long ownerId;

    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;
    private Long deptId;
    private LocalDateTime nextFollowTime;
    private Long convertedCustomerId;
    private String remark;
}
