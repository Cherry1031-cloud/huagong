package com.huagong.erp.platform.approval.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ApprovalQuery extends PageParam {

    private String bizType;

    private String status;

    private Long employeeId;

    private Long deptId;
}
