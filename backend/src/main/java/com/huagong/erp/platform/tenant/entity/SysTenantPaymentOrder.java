package com.huagong.erp.platform.tenant.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_tenant_payment_order")
public class SysTenantPaymentOrder extends BaseEntity {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_PAID = "PAID";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    private Long billId;

    private String orderNo;

    private String channel;

    private BigDecimal amount;

    private String status;

    private Integer autoCharge;

    private Integer attempts;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime nextAttemptAt;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String lastError;

    private String payUrl;

    private String providerTradeNo;

    private String callbackPayload;

    private LocalDateTime paidAt;
}
