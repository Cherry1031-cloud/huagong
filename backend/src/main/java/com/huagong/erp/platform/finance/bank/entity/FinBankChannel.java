package com.huagong.erp.platform.finance.bank.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("fin_bank_channel")
public class FinBankChannel extends BaseEntity {

    private String name;

    private Long bankAccountId;

    private String provider;

    private String apiUrl;

    private String appKey;

    private String appSecret;

    private Integer enabled;

    private LocalDateTime lastSyncAt;

    private String remark;
}
