package com.huagong.erp.platform.approval.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("sys_approval_flow")
public class SysApprovalFlow extends BaseEntity {

    private String bizType;

    private String name;

    private BigDecimal minAmount;

    private Integer enabled;

    private String remark;
}
