package com.huagong.erp.platform.inventory.transfer.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("inv_transfer_item")
public class InvTransferItem extends BaseEntity {

    private Long transferId;

    private Long productId;

    private String productName;

    private String batchNo;

    private String serialNos;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal amount;

    private String remark;
}
