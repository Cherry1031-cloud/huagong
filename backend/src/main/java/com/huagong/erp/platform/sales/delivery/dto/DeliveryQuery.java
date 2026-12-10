package com.huagong.erp.platform.sales.delivery.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DeliveryQuery extends PageParam {

    private Long contractId;

    private String status;

    private Long employeeId;

    private Long deptId;
}
