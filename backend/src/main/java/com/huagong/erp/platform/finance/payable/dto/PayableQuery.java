package com.huagong.erp.platform.finance.payable.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PayableQuery extends PageParam {

    private Long supplierId;

    private String status;
}
