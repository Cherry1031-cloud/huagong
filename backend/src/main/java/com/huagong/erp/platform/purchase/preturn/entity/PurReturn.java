package com.huagong.erp.platform.purchase.preturn.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("pur_return")
public class PurReturn extends BaseEntity {

    private String code;

    private Long supplierId;

    private Long purchaseOrderId;

    private Long warehouseId;

    private LocalDate returnDate;

    private String status;

    private BigDecimal totalQuantity;

    private BigDecimal totalAmount;

    private String remark;
}
