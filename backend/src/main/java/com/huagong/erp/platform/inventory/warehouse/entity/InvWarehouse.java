package com.huagong.erp.platform.inventory.warehouse.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("inv_warehouse")
public class InvWarehouse extends BaseEntity {

    private Long companyId;

    private String code;

    private String name;

    private String address;

    private String manager;

    private String phone;

    private Integer status;

    private String remark;
}
