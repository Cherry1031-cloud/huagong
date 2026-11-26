package com.huagong.erp.platform.sales.quotation.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("sal_quotation_item")
public class SalQuotationItem extends BaseEntity {

    private Long quotationId;

    private Integer lineNo;

    private Long productId;

    private String productName;

    private String spec;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal taxRate;

    private BigDecimal discountRate;

    private BigDecimal amountInclTax;

    private BigDecimal amountExclTax;

    private BigDecimal taxAmount;

    private BigDecimal costPrice;

    private BigDecimal costAmount;

    private String remark;
}
