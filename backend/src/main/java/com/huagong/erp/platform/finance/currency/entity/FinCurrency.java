package com.huagong.erp.platform.finance.currency.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("fin_currency")
public class FinCurrency extends BaseEntity {

    private String code;

    private String name;

    private String symbol;

    private BigDecimal rateToBase;

    private Integer status;

    private String remark;
}
