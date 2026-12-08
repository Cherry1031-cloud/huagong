package com.huagong.erp.platform.finance.expense.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("fin_expense")
public class FinExpense extends BaseEntity {

    private Long companyId;

    private String code;

    private Long applicantId;

    private Long deptId;

    private String title;

    private LocalDate expenseDate;

    private BigDecimal totalAmount;

    private String status;

    private String payee;

    private String remark;

    private LocalDateTime submittedAt;

    private LocalDateTime approvedAt;

    private LocalDateTime paidAt;
}
