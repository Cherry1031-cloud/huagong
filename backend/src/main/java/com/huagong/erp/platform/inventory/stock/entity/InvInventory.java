package com.huagong.erp.platform.inventory.stock.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("inv_inventory")
public class InvInventory extends BaseEntity {

    private Long productId;

    private Long warehouseId;

    private BigDecimal quantity;

    private BigDecimal avgCost;
}
