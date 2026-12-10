package com.huagong.erp.platform.performance.commission.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CommissionQuery extends PageParam {

    private Long userId;

    private Long employeeId;

    private Long deptId;

    private String period;
}
