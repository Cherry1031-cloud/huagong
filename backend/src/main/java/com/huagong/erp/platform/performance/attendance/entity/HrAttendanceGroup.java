package com.huagong.erp.platform.performance.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("hr_attendance_group")
public class HrAttendanceGroup extends BaseEntity {

    public static final String METHOD_WIFI = "WIFI";
    public static final String METHOD_LOCATION = "LOCATION";
    public static final String METHOD_FIELD = "FIELD";

    private String name;

    private Long shiftId;

    private String clockMethods;

    private String wifiSsids;

    private String wifiBssids;

    private String allowedIpCidrs;

    /** JSON array of clock locations */
    private String locations;

    private Boolean fieldEnabled;

    private Boolean fieldNeedReason;

    private Integer lateGraceMinutes;

    private Integer earlyGraceMinutes;

    private Boolean lateDeductEnabled;

    /** PER_TIME: 每次固定金额；PER_MINUTE: 每分钟金额 */
    private String lateDeductMode;

    private BigDecimal lateDeductAmount;

    private Integer lateDeductFreeCount;

    private BigDecimal lateDeductCap;

    private Boolean overtimeEnabled;

    private Integer overtimeThresholdMinutes;

    private Boolean allowMakeup;

    private Boolean isDefault;

    private Integer status;

    private Integer sort;
}
