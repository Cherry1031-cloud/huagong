package com.huagong.erp.platform.menu.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_menu")
public class SysMenu extends BaseEntity {

    private Long parentId;

    private String routeName;

    private String title;

    private String type;

    private String path;

    private String component;

    private String redirect;

    private String permission;

    private String icon;

    private Integer sort;

    private Integer visible;

    private Integer keepAlive;

    private Integer constant;

    private Integer status;

    private Integer platformOnly;
}
