package com.huagong.erp.platform.integration.webhook.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_webhook")
public class SysWebhook extends BaseEntity {

    private String name;

    private String channel;

    private String webhookUrl;

    private String secret;

    private String events;

    private Integer enabled;

    private String remark;
}
