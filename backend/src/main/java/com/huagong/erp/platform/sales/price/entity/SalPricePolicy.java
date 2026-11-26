package com.huagong.erp.platform.sales.price.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("sal_price_policy")
public class SalPricePolicy extends BaseEntity {

    private String name;

    private Long customerId;

    private Long productId;

    private BigDecimal discountRate;

    private BigDecimal minQuantity;

    private Integer priority;

    private LocalDate startDate;

    private LocalDate endDate;

    private Integer status;

    private String remark;
}
