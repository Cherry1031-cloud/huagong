package com.huagong.erp.platform.sales.aftersale.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AfterSaleQuery extends PageParam {

    private String status;

    private String type;

    private Long companyId;

    private Long employeeId;

    private Long deptId;
}
