package com.huagong.erp.platform.hr.employee.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@TableName("hr_employee_change")
public class HrEmployeeChange extends BaseEntity {

    private Long employeeId;
    private String changeType;
    private LocalDate effectiveDate;
    private Long fromDeptId;
    private Long toDeptId;
    private Long fromPostId;
    private Long toPostId;
    private String reason;
    private String status;
}
