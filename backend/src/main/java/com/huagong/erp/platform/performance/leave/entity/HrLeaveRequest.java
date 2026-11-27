package com.huagong.erp.platform.performance.leave.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("hr_leave_request")
public class HrLeaveRequest extends BaseEntity {

    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String CANCELLED = "CANCELLED";

    private String code;

    private Long userId;

    private Long typeId;

    private String typeName;

    private LocalDate startDate;

    private LocalDate endDate;

    private BigDecimal days;

    private String halfDay;

    private String reason;

    private String status;

    private Long approvalInstanceId;
}
