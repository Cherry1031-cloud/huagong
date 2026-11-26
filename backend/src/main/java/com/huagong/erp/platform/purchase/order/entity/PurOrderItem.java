package com.huagong.erp.platform.purchase.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("pur_order_item")
public class PurOrderItem extends BaseEntity {

    private Long orderId;

    private Long productId;

    private String productName;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal receivedQuantity;

    private BigDecimal unitPrice;

    private BigDecimal amount;

    private String remark;
}
