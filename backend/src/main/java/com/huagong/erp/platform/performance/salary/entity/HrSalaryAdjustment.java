package com.huagong.erp.platform.performance.salary.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("hr_salary_adjustment")
public class HrSalaryAdjustment {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long userId;

    private BigDecimal beforeBase;

    private BigDecimal afterBase;

    private BigDecimal beforeSocial;

    private BigDecimal afterSocial;

    private BigDecimal beforeFund;

    private BigDecimal afterFund;

    private LocalDate effectiveDate;

    private String reason;

    private Long operatorId;

    private LocalDateTime createdAt;
}
