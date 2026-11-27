package com.huagong.erp.platform.performance.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalTime;

@Getter
@Setter
@TableName("hr_attendance_setting")
public class HrAttendanceSetting extends BaseEntity {

    private LocalTime workStart;

    private LocalTime workEnd;

    private Integer flexMinutes;

    private String companyNetworkName;

    private String allowedIpCidrs;

    private String allowedSsids;

    private String allowedBssids;
}
