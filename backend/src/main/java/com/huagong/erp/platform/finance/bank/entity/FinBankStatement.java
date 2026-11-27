package com.huagong.erp.platform.finance.bank.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("fin_bank_statement")
public class FinBankStatement extends BaseEntity {

    private Long bankAccountId;

    private LocalDate transactionDate;

    private String direction;

    private BigDecimal amount;

    private String counterparty;

    private String summary;

    private String externalId;

    private String status;

    private String matchedType;

    private Long matchedId;

    private String matchedNo;

    private LocalDateTime matchedAt;

    private String remark;
}
