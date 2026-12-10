package com.huagong.erp.platform.sales.quotation.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class QuotationQuery extends PageParam {

    private String status;

    private Long customerId;

    private Long ownerId;

    private Long employeeId;

    private Long deptId;
}
