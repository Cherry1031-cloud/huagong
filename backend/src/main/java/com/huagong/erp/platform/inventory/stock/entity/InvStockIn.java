package com.huagong.erp.platform.inventory.stock.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("inv_stock_in")
public class InvStockIn extends BaseEntity {

    private Long companyId;

    private Long locationId;

    private String code;

    private Long warehouseId;

    private LocalDate bizDate;

    private String status;

    private BigDecimal totalQuantity;

    private BigDecimal totalAmount;

    private String remark;
}
