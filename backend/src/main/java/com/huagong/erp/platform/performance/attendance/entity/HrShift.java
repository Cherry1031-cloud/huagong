package com.huagong.erp.platform.performance.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalTime;

@Getter
@Setter
@TableName("hr_shift")
public class HrShift extends BaseEntity {

    public static final String TYPE_FIXED = "FIXED";
    public static final String TYPE_FLEX = "FLEX";
    public static final String TYPE_FREE = "FREE";

    private String name;

    private String shiftType;

    private LocalTime workStart;

    private LocalTime workEnd;

    /** JSON array: [{"start":"09:00","end":"12:00"}] */
    private String segments;

    private Integer flexStartMinutes;

    private Integer flexEndMinutes;

    /** ISO day-of-week numbers, 1=Monday .. 7=Sunday */
    private String workDays;

    private String color;

    private Integer status;

    private Integer sort;
}
