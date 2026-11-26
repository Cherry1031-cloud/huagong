package com.huagong.erp.platform.finance.receivable.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReceivableQuery extends PageParam {

    private String status;
}
