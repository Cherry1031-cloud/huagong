package com.huagong.erp.platform.tenant.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_dunning_message")
public class SysDunningMessage extends BaseEntity {

    public static final String CHANNEL_EMAIL = "EMAIL";
    public static final String CHANNEL_SMS = "SMS";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_DEAD = "DEAD";

    public static final String DELIVERY_PENDING = "PENDING";
    public static final String DELIVERY_DELIVERED = "DELIVERED";
    public static final String DELIVERY_FAILED = "FAILED";

    private Long billId;

    private String channel;

    private String recipient;

    private String subject;

    private String content;

    private String status;

    private Integer attempts;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime nextAttemptAt;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String lastError;

    private String providerMessageId;

    private String deliveryStatus;

    private LocalDateTime deliveredAt;

    private LocalDateTime sentAt;
}
