package com.huagong.erp.platform.performance.leave.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("hr_leave_type")
public class HrLeaveType extends BaseEntity {

    private String code;

    private String name;

    private BigDecimal annualQuotaDays;

    private Integer status;

    private Integer sort;
}
