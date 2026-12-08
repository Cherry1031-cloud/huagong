package com.huagong.erp.platform.finance.bank.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("fin_bank_account")
public class FinBankAccount extends BaseEntity {

    private Long companyId;

    private String name;

    private String accountNo;

    private String bankName;

    private String glAccountCode;

    private String currency;

    private BigDecimal openingBalance;

    private Integer status;

    private String remark;
}
