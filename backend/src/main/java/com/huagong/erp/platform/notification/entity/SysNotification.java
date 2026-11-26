package com.huagong.erp.platform.notification.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_notification")
public class SysNotification extends BaseEntity {

    private String type;

    private String title;

    private String content;

    private String bizType;

    private Long bizId;

    private String level;

    private Integer readFlag;

    private Long userId;
}
