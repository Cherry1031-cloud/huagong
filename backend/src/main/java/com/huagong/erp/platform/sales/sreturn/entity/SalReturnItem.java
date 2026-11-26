package com.huagong.erp.platform.sales.sreturn.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("sal_return_item")
public class SalReturnItem extends BaseEntity {

    private Long returnId;

    private Long productId;

    private String productName;

    private String spec;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal amount;

    private BigDecimal costPrice;

    private String remark;
}
