package com.huagong.erp.platform.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_tenant")
public class SysTenant {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String code;

    private String name;

    private String plan;

    private Integer maxUsers;

    private String logoUrl;

    private String themeColor;

    private String domain;

    private String billingEmail;

    private String billingPhone;

    private Integer autoRenew;

    private Integer autoCharge;

    private String paymentCustomerId;

    private Integer requireMfa;

    private Integer status;

    private LocalDate expireAt;

    private String remark;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic(value = "null", delval = "now()")
    private LocalDateTime deletedAt;
}
