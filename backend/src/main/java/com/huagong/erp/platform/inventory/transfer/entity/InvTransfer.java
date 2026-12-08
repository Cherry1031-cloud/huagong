package com.huagong.erp.platform.inventory.transfer.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("inv_transfer")
public class InvTransfer extends BaseEntity {

    private Long companyId;

    private String code;

    private Long fromWarehouseId;

    private Long fromLocationId;

    private Long toWarehouseId;

    private Long toLocationId;

    private LocalDate bizDate;

    private String status;

    private BigDecimal totalQuantity;

    private BigDecimal totalAmount;

    private String remark;
}
