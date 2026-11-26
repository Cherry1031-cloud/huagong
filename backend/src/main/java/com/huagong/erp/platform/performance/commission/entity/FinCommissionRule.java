package com.huagong.erp.platform.performance.commission.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("fin_commission_rule")
public class FinCommissionRule extends BaseEntity {

    private String name;

    private BigDecimal minProfit;

    private BigDecimal maxProfit;

    private BigDecimal rate;

    private Integer status;

    private String remark;
}
