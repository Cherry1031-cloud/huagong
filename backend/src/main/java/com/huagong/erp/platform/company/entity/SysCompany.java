package com.huagong.erp.platform.company.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_company")
public class SysCompany extends BaseEntity {

    private String code;

    private String name;

    private Integer sort;

    private Integer status;

    private Integer isDefault;
}
