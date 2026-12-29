package com.huagong.erp.platform.sales.sreturn.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 销售退货产生的客户应退款（客户已付款部分退货时形成）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sal_refund")
public class SalRefund extends BaseEntity {

    public static final String PENDING = "PENDING";
    public static final String REFUNDED = "REFUNDED";

    private String code;
    private Long returnId;
    private Long contractId;
    private Long customerId;
    private BigDecimal amount;
    private String status;
    private LocalDateTime refundedAt;
    private Long refundedBy;
    private String remark;
}
