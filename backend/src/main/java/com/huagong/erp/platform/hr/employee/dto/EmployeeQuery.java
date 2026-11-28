package com.huagong.erp.platform.hr.employee.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EmployeeQuery extends PageParam {

    private String status;

    private Long deptId;

    private Long companyId;
}
