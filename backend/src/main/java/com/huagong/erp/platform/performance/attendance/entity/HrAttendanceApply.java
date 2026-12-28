package com.huagong.erp.platform.performance.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("hr_attendance_apply")
public class HrAttendanceApply extends BaseEntity {

    public static final String TYPE_MAKEUP = "MAKEUP";
    public static final String TYPE_OVERTIME = "OVERTIME";
    public static final String TYPE_OUTING = "OUTING";
    public static final String TYPE_TRIP = "TRIP";

    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String CANCELLED = "CANCELLED";

    private String code;

    private Long userId;

    private String applyType;

    private LocalDate applyDate;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private Integer slotNo;

    private String clockType;

    private BigDecimal duration;

    private String reason;

    private String status;

    private Long approvalInstanceId;

    private String remark;
}
