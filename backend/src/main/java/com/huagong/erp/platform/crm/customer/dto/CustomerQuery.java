package com.huagong.erp.platform.crm.customer.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerQuery extends PageParam {

    private String type;

    private String level;

    private String intentLevel;

    private Integer status;

    private Long ownerId;

    private Long employeeId;

    private Long deptId;
}
