package com.huagong.erp.platform.purchase.supplier.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("pur_supplier")
public class PurSupplier extends BaseEntity {

    private String code;

    private String name;

    private String contact;

    private String phone;

    private String email;

    private String address;

    private Integer status;

    private String remark;
}
