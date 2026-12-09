package com.huagong.erp.platform.inventory.location.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("inv_location")
public class InvLocation extends BaseEntity {

    private Long warehouseId;
    private String temperatureZone;
    private String isolationType;
    private String code;
    private String name;
    private Integer status;
    private String remark;
}
