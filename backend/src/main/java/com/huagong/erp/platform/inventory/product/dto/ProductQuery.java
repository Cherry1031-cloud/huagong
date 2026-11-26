package com.huagong.erp.platform.inventory.product.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductQuery extends PageParam {

    private String category;

    private Integer status;
}
