package com.huagong.erp.platform.sales.channel.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("sal_channel_order")
public class SalChannelOrder extends BaseEntity {

    private String channel;

    private String externalNo;

    private Long customerId;

    private String customerName;

    private LocalDate orderDate;

    private BigDecimal totalAmount;

    private String status;

    private Long contractId;

    private String remark;
}
