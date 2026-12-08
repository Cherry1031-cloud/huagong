package com.huagong.erp.platform.sales.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sal_receipt_record")
public class SalReceiptRecord extends BaseEntity {

    private Long planId;

    private Long contractId;

    private Long customerId;

    private BigDecimal amount;

    private Long receivedBy;

    private LocalDateTime receivedAt;

    private LocalDate receiveDate;

    private String remark;
}
