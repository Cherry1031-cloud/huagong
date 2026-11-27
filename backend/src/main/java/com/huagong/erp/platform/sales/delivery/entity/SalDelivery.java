package com.huagong.erp.platform.sales.delivery.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("sal_delivery")
public class SalDelivery extends BaseEntity {

    private String code;

    private Long contractId;

    private Long warehouseId;

    private LocalDate deliveryDate;

    private String status;

    private BigDecimal totalQuantity;

    private BigDecimal totalAmount;

    private BigDecimal totalCost;

    private String remark;
}
