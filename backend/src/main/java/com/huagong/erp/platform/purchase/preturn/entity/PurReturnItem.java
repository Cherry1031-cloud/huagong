package com.huagong.erp.platform.purchase.preturn.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("pur_return_item")
public class PurReturnItem extends BaseEntity {

    private Long returnId;

    private Long productId;

    private String productName;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal amount;

    private String remark;
}
