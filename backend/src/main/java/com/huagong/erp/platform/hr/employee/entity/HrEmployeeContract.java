package com.huagong.erp.platform.hr.employee.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@TableName("hr_employee_contract")
public class HrEmployeeContract extends BaseEntity {

    private Long employeeId;
    private String contractNo;
    private String contractType;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;
    private String remark;
}
