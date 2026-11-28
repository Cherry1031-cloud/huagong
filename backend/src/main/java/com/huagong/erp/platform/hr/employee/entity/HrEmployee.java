package com.huagong.erp.platform.hr.employee.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@TableName("hr_employee")
public class HrEmployee extends BaseEntity {

    private String employeeNo;
    private String name;
    private String gender;
    private String phone;
    private String email;
    private String idCard;
    private Long companyId;
    private Long deptId;
    private Long postId;
    private Long userId;
    private LocalDate hireDate;
    private String status;
    private String address;
    private String emergencyContact;
    private String emergencyPhone;
    private String remark;
}
