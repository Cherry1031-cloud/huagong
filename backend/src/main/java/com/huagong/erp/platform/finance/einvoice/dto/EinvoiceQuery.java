package com.huagong.erp.platform.finance.einvoice.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EinvoiceQuery extends PageParam {

    private String status;
}
