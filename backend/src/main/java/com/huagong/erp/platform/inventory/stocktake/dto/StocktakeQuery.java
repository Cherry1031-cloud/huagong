package com.huagong.erp.platform.inventory.stocktake.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StocktakeQuery extends PageParam {

    private Long warehouseId;

    private String status;

    private Long employeeId;

    private Long deptId;
}
