package com.huagong.erp.platform.dict.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_dict_type")
public class SysDictType extends BaseEntity {

    private String type;

    private String name;

    private Integer status;

    private String remark;
}
