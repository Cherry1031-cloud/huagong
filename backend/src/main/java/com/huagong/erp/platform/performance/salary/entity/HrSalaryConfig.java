package com.huagong.erp.platform.performance.salary.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("hr_salary_config")
public class HrSalaryConfig extends BaseEntity {

    private Long userId;

    private BigDecimal baseSalary;

    private BigDecimal socialBase;

    private BigDecimal socialRate;

    private BigDecimal fundBase;

    private BigDecimal fundRate;

    private BigDecimal performanceBase;

    private Integer status;

    private String remark;
}
