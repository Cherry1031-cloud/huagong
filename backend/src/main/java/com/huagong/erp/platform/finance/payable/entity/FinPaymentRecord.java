package com.huagong.erp.platform.finance.payable.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("fin_payment_record")
public class FinPaymentRecord extends BaseEntity {

    private Long payableId;

    private BigDecimal amount;

    private String currency;

    private BigDecimal exchangeRate;

    private BigDecimal baseAmount;

    private BigDecimal apAmount;

    private BigDecimal fxGainLoss;

    private LocalDate payDate;

    private String method;

    private String remark;
}
