package com.huagong.erp.platform.approval.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_approval_instance")
public class SysApprovalInstance extends BaseEntity {

    private Long flowId;

    private String bizType;

    private Long bizId;

    private String bizNo;

    private String title;

    private BigDecimal amount;

    private Long applicantId;

    private String payload;

    private String status;

    private Integer currentStep;

    private Integer totalSteps;

    private LocalDateTime completedAt;
}
