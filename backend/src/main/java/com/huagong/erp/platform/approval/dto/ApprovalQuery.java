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

    /** TODO = 待我审批（当前用户可审批的当前节点待办）；MINE = 我发起的；空 = 原有可见范围。 */
    private String viewType;
}
