package com.huagong.erp.platform.performance.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@TableName("hr_holiday")
public class HrHoliday extends BaseEntity {

    public static final String HOLIDAY = "HOLIDAY";
    public static final String WORKDAY = "WORKDAY";

    private LocalDate holidayDate;

    private String name;

    private String type;
}
