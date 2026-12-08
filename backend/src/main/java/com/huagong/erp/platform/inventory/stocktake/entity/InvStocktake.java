package com.huagong.erp.platform.inventory.stocktake.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("inv_stocktake")
public class InvStocktake extends BaseEntity {

    private Long companyId;

    private String code;

    private Long warehouseId;

    private Long locationId;

    private LocalDate bizDate;

    private String status;

    private BigDecimal totalQuantity;

    private BigDecimal diffQuantity;

    private String remark;
}
