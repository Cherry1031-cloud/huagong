package com.huagong.erp.platform.dept.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_dept")
public class SysDept extends BaseEntity {

    private Long parentId;

    private String name;

    private String code;

    private String leader;

    private String phone;

    private Integer sort;

    private Integer status;
}
