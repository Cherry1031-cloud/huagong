package com.huagong.erp.platform.finance.ledger.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("fin_voucher_entry")
public class FinVoucherEntry extends BaseEntity {

    private Long voucherId;

    private Integer lineNo;

    private Long accountId;

    private String accountCode;

    private String accountName;

    private String summary;

    private BigDecimal debit;

    private BigDecimal credit;
}
