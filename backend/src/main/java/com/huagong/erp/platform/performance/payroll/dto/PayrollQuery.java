package com.huagong.erp.platform.performance.payroll.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PayrollQuery extends PageParam {

    private String period;

    private String status;

    private Long employeeId;

    private Long deptId;
}
