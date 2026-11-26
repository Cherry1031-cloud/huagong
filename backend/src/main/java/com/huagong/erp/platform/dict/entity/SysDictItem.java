package com.huagong.erp.platform.dict.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_dict_item")
public class SysDictItem extends BaseEntity {

    private String type;

    private String label;

    private String value;

    private Integer sort;

    private String color;

    private Integer status;

    private String remark;
}
