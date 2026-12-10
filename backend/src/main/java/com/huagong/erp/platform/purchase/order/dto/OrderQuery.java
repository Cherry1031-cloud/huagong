package com.huagong.erp.platform.purchase.order.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderQuery extends PageParam {

    private Long supplierId;

    private String status;

    private Long employeeId;

    private Long deptId;
}
