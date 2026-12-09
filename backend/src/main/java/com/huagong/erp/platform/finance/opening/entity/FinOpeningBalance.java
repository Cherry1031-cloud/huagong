package com.huagong.erp.platform.finance.opening.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("fin_opening_balance")
public class FinOpeningBalance extends BaseEntity {

    private Long companyId;

    private Integer fiscalYear;

    private Long accountId;

    private BigDecimal debitAmount;

    private BigDecimal creditAmount;
}
