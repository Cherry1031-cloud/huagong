package com.huagong.erp.platform.role.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_role")
public class SysRole extends BaseEntity {

    private String code;

    private String name;

    private String dataScope;

    private Integer sort;

    private Integer status;

    private String remark;
}
