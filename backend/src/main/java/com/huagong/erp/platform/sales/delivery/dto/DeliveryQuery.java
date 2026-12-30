package com.huagong.erp.platform.sales.delivery.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DeliveryQuery extends PageParam {

    private Long contractId;

    private String status;

    /** 物流状态：PENDING / SHIPPED / RECEIVED */
    private String logisticsStatus;

    private Long employeeId;

    private Long deptId;
}
