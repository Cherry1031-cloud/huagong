package com.huagong.erp.platform.inventory.warehouse.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class WarehouseQuery extends PageParam {

    private Integer status;
}
