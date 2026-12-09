package com.huagong.erp.platform.crm.customer.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Append-only trail of public-pool movements (release / claim / assign / recycle).
 */
@Getter
@Setter
@TableName("crm_customer_pool_log")
public class CrmCustomerPoolLog {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long customerId;

    private String action;

    private Long fromOwnerId;

    private Long toOwnerId;

    private Long operatorId;

    private String reason;

    private LocalDateTime createdAt;
}
