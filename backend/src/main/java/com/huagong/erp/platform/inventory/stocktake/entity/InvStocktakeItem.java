package com.huagong.erp.platform.inventory.stocktake.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("inv_stocktake_item")
public class InvStocktakeItem extends BaseEntity {

    private Long stocktakeId;

    private Long productId;

    private String productName;

    private String unit;

    private BigDecimal bookQty;

    private BigDecimal actualQty;

    private BigDecimal diffQty;

    private String serialNos;

    private BigDecimal unitPrice;

    private String remark;
}
