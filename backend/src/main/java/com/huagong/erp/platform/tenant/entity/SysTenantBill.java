package com.huagong.erp.platform.tenant.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_tenant_bill")
public class SysTenantBill extends BaseEntity {

    private String billNo;

    private String plan;

    private Integer seats;

    private LocalDate periodStart;

    private LocalDate periodEnd;

    private BigDecimal amount;

    private String status;

    private LocalDateTime paidAt;

    private LocalDateTime notifiedAt;

    private String remark;
}
