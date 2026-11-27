package com.huagong.erp.platform.performance.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("hr_attendance_clock")
public class HrAttendanceClock extends BaseEntity {

    public static final String IN = "IN";
    public static final String OUT = "OUT";

    public static final String METHOD_COMPANY = "COMPANY";
    public static final String METHOD_FIELD = "FIELD";

    public static final String STATUS_NORMAL = "NORMAL";
    public static final String STATUS_LATE = "LATE";
    public static final String STATUS_EARLY = "EARLY";
    public static final String STATUS_FIELD = "FIELD";

    private Long userId;

    private LocalDate workDate;

    private String clockType;

    private LocalDateTime clockTime;

    private String method;

    private String sourceIp;

    private String wifiSsid;

    private String wifiBssid;

    private Long locationId;

    private String reason;

    private String status;
}
