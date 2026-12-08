package com.huagong.erp.platform.finance.ledger.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("fin_voucher")
public class FinVoucher extends BaseEntity {

    private Long companyId;

    private String code;

    private LocalDate voucherDate;

    private String period;

    private String status;

    private String sourceType;

    private Long sourceId;

    private String sourceNo;

    private BigDecimal totalDebit;

    private BigDecimal totalCredit;

    private String remark;

    private LocalDateTime postedAt;
}
