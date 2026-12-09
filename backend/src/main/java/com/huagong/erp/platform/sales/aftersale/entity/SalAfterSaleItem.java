package com.huagong.erp.platform.sales.aftersale.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("sal_after_sale_item")
public class SalAfterSaleItem extends BaseEntity {

    private Long afterSaleId;
    private Long productId;
    private String productName;
    private BigDecimal quantity;
    private Long warehouseId;
    private Long locationId;
    private String batchNo;
    private Long replacementProductId;
    private BigDecimal replacementQuantity;
    private Long stockInId;
    private Long stockOutId;
}
