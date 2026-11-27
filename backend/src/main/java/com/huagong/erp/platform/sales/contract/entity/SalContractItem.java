package com.huagong.erp.platform.sales.contract.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("sal_contract_item")
public class SalContractItem extends BaseEntity {

    private Long contractId;

    private Integer lineNo;

    private Long productId;

    private String productName;

    private String spec;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal deliveredQuantity;

    private BigDecimal unitPrice;

    private BigDecimal taxRate;

    private BigDecimal discountRate;

    private BigDecimal amountInclTax;

    private BigDecimal amountExclTax;

    private BigDecimal taxAmount;

    private BigDecimal costPrice;

    private BigDecimal costAmount;

    private LocalDate deliveryDate;

    private String remark;
}
