package com.huagong.erp.platform.crm.followup.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("crm_follow_up")
public class CrmFollowUp extends BaseEntity {

    private Long customerId;

    private Long contactId;

    private String type;

    private String content;

    private LocalDateTime nextTime;

    private Long ownerId;

    private Long deptId;
}
