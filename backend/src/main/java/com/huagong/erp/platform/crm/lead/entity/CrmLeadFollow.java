package com.huagong.erp.platform.crm.lead.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("crm_lead_follow")
public class CrmLeadFollow extends BaseEntity {

    private Long leadId;

    private String content;

    private LocalDateTime nextFollowTime;

    private Long ownerId;

    private Long deptId;
}
