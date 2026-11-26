package com.huagong.erp.platform.finance.period.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("fin_period")
public class FinPeriod extends BaseEntity {

    private String period;

    private String status;

    private LocalDateTime closedAt;

    private Long closedBy;

    private String remark;
}
