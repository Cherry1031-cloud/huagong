package com.huagong.erp.platform.sales.sreturn.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SalesReturnQuery extends PageParam {

    private Long customerId;

    private String status;

    private Long employeeId;

    private Long deptId;
}
