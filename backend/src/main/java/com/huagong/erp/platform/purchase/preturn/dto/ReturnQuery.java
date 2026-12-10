package com.huagong.erp.platform.purchase.preturn.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReturnQuery extends PageParam {

    private Long supplierId;

    private String status;

    private Long employeeId;

    private Long deptId;
}
