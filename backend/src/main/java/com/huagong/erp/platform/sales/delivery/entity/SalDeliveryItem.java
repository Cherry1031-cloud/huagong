package com.huagong.erp.platform.sales.delivery.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("sal_delivery_item")
public class SalDeliveryItem extends BaseEntity {

    private Long deliveryId;

    private Long contractItemId;

    private Long productId;

    private String productName;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal amount;

    private BigDecimal unitCost;

    private BigDecimal costAmount;

    private String remark;
}
