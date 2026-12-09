package com.huagong.erp.platform.inventory.stock.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("inv_stock_in_item")
public class InvStockInItem extends BaseEntity {

    private Long stockInId;

    private Long productId;

    private String productName;

    private String batchNo;

    private String serialNos;

    private LocalDate productionDate;

    private LocalDate expiryDate;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal amount;

    private String remark;
}
