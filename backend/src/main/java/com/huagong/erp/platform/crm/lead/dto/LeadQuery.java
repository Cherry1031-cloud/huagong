package com.huagong.erp.platform.crm.lead.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LeadQuery extends PageParam {

    private String status;

    private Long ownerId;

    private Long companyId;

    private Long employeeId;

    private Long deptId;
}
