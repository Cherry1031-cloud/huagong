package com.huagong.erp.platform.finance.payable.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("fin_payable")
public class FinPayable extends BaseEntity {

    private Long companyId;

    private Long purchaseOrderId;

    private Long expenseId;

    private Long invoiceId;

    private String sourceType;

    private String orderCode;

    private Long supplierId;

    private BigDecimal totalAmount;

    private String currency;

    private BigDecimal exchangeRate;

    private BigDecimal baseTotalAmount;

    private BigDecimal paidAmount;

    private BigDecimal basePaidAmount;

    private LocalDate dueDate;

    private String status;

    private String remark;
}
