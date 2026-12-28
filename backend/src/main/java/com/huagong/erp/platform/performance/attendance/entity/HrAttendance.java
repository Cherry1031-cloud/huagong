package com.huagong.erp.platform.performance.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("hr_attendance")
public class HrAttendance extends BaseEntity {

    private String period;

    private Long userId;

    private BigDecimal standardDays;

    private BigDecimal attendanceDays;

    private BigDecimal leaveDays;

    private BigDecimal absentDays;

    private BigDecimal overtimeHours;

    private Integer lateCount;

    private Integer lateMinutes;

    private String remark;
}
