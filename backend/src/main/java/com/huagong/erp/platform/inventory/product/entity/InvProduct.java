package com.huagong.erp.platform.inventory.product.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("inv_product")
public class InvProduct extends BaseEntity {

    private String code;

    private String name;

    private String spec;

    private String category;

    private String unit;

    private String barcode;

    private String storageZone;

    private Integer hazardFlag;

    private BigDecimal purchasePrice;

    private BigDecimal salePrice;

    private BigDecimal safetyStock;

    private Integer status;

    private String remark;
}
