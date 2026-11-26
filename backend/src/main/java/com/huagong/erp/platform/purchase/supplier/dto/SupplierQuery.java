package com.huagong.erp.platform.purchase.supplier.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SupplierQuery extends PageParam {

    private Integer status;
}
