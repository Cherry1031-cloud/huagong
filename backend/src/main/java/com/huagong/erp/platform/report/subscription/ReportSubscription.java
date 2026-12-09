package com.huagong.erp.platform.report.subscription;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_report_subscription")
public class ReportSubscription extends BaseEntity {

    private String reportCode;

    private String title;

    private String cronExpression;

    private String paramsJson;

    private Long ownerId;

    private Integer enabled;

    private LocalDateTime lastRunAt;
}
