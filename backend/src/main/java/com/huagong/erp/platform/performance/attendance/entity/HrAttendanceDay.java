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
@TableName("hr_attendance_day")
public class HrAttendanceDay extends BaseEntity {

    public static final String TYPE_WORKDAY = "WORKDAY";
    public static final String TYPE_REST = "REST";
    public static final String TYPE_HOLIDAY = "HOLIDAY";
    public static final String TYPE_LEAVE = "LEAVE";

    public static final String STATUS_NORMAL = "NORMAL";
    public static final String STATUS_LATE = "LATE";
    public static final String STATUS_EARLY = "EARLY";
    public static final String STATUS_LATE_EARLY = "LATE_EARLY";
    public static final String STATUS_MISSING = "MISSING";
    public static final String STATUS_ABSENT = "ABSENT";
    public static final String STATUS_LEAVE = "LEAVE";
    public static final String STATUS_REST = "REST";
    public static final String STATUS_HOLIDAY = "HOLIDAY";

    private Long userId;

    private LocalDate workDate;

    private Long groupId;

    private Long shiftId;

    private String dayType;

    private String status;

    private LocalDateTime inTime;

    private LocalDateTime outTime;

    private Integer lateMinutes;

    private Integer lateCount;

    private Integer earlyMinutes;

    private Integer absentMinutes;

    private Integer workMinutes;

    private Integer overtimeMinutes;

    private Integer missingCount;

    private BigDecimal leaveDays;

    private String remark;

    private Integer manualOverride;
}
