package com.huagong.erp.platform.finance.invoice.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("fin_invoice_receipt")
public class FinInvoiceReceipt extends BaseEntity {

    private Long invoiceId;

    private Long receiptId;

    private BigDecimal baseAmount;
}
