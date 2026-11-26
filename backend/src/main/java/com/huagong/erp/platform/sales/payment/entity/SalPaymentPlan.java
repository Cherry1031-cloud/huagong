package com.huagong.erp.platform.sales.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("sal_payment_plan")
public class SalPaymentPlan extends BaseEntity {

    private Long contractId;

    private String sourceType;

    private Long customerId;

    private String sourceNo;

    private Integer seq;

    private LocalDate planDate;

    private BigDecimal ratio;

    private BigDecimal amount;

    private BigDecimal receivedAmount;

    private String status;

    private String remark;
}
