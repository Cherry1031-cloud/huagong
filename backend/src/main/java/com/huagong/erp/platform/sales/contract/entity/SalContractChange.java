package com.huagong.erp.platform.sales.contract.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sal_contract_change")
public class SalContractChange {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long contractId;

    private String changeType;

    private String sourceType;

    private Long sourceId;

    private String summary;

    private String beforeJson;

    private String afterJson;

    private Long operatorId;

    private LocalDateTime createdAt;
}
