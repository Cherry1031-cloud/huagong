package com.huagong.erp.platform.approval.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_approval_task")
public class SysApprovalTask extends BaseEntity {

    private Long instanceId;

    private Integer stepNo;

    private String roleCode;

    private String approvalMode;

    private Integer requiredApprovals;

    private String status;

    private Long approverId;

    private String comment;

    private LocalDateTime actedAt;
}
