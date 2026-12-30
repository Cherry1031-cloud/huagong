package com.huagong.erp.platform.inventory.batch.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("inv_stock_batch")
public class InvStockBatch extends BaseEntity {

    private Long productId;

    private Long warehouseId;

    private String batchNo;

    private LocalDate productionDate;

    private LocalDate expiryDate;

    private BigDecimal quantity;

    private BigDecimal unitCost;

    private String qualityStatus;
}
