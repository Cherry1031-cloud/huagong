package com.huagong.erp.platform.sales.aftersale.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sal_after_sale")
public class SalAfterSale extends BaseEntity {

    private Long companyId;
    private String ticketNo;
    private Long customerId;
    private Long contractId;
    private String type;
    private String status;

    private String inventoryStatus;
    private String description;
    private String resolution;
    private Long ownerId;
    private Long deptId;
}
