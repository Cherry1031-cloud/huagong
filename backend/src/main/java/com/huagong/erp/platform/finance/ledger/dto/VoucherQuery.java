package com.huagong.erp.platform.finance.ledger.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VoucherQuery extends PageParam {

    private String period;

    private String status;

    private String sourceType;
}
