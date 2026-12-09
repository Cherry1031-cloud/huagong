package com.huagong.erp.platform.approval.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("sys_approval_flow_step")
public class SysApprovalFlowStep extends BaseEntity {

    private Long flowId;

    private Integer stepNo;

    private String roleCode;

    private String approvalMode;

    private BigDecimal approvalRatio;

    private Integer approvalCount;

    private String conditionOperator;

    private BigDecimal conditionAmount;

    private String conditionExpression;
}
