package com.huagong.erp.platform.finance.ledger.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AccountQuery extends PageParam {

    private String category;

    private Integer status;
}
