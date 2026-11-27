package com.huagong.erp.platform.finance.einvoice.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("fin_einvoice")
public class FinEinvoice extends BaseEntity {

    private Long invoiceId;

    private String invoiceNo;

    private String einvoiceNo;

    private String buyerName;

    private String buyerTaxNo;

    private String sellerName;

    private String sellerTaxNo;

    private String currency;

    private BigDecimal amountExclTax;

    private BigDecimal taxAmount;

    private BigDecimal totalAmount;

    private BigDecimal baseTotalAmount;

    private String status;

    private LocalDateTime issuedAt;

    private Long issuedBy;

    private String remark;
}
