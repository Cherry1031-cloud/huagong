package com.huagong.erp.platform.sales.price.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PricePolicyQuery extends PageParam {

    private Integer status;

    private Long customerId;

    private Long productId;
}
