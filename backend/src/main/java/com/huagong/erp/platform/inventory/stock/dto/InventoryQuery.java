package com.huagong.erp.platform.inventory.stock.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InventoryQuery extends PageParam {

    private Long productId;

    private Long warehouseId;
}
