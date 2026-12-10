package com.huagong.erp.platform.crm.followup.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;
@Getter
@Setter
@TableName("crm_follow_up")
public class CrmFollowUp extends BaseEntity implements EmployeeSnapshot {

    private Long customerId;

    private Long contactId;

    private String type;

    private String content;

    private LocalDateTime nextTime;

    private Long ownerId;

    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;

    private Long deptId;
}
