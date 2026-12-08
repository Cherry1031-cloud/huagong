package com.huagong.erp.platform.inventory.stock.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("inv_inventory_transaction")
public class InvInventoryTransaction {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long productId;

    private Long warehouseId;

    private Long locationId;

    private String bizType;

    private Long bizId;

    private String bizNo;

    private String batchNo;

    private LocalDate expiryDate;

    private String direction;

    private BigDecimal quantity;

    private BigDecimal beforeQty;

    private BigDecimal afterQty;

    private BigDecimal unitPrice;

    private BigDecimal unitCost;

    private BigDecimal costAmount;

    private LocalDateTime occurredAt;

    private LocalDateTime createdAt;
}
