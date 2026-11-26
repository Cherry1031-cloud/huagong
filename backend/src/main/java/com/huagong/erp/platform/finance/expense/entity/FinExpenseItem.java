package com.huagong.erp.platform.finance.expense.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("fin_expense_item")
public class FinExpenseItem extends BaseEntity {

    private Long expenseId;

    private LocalDate expenseDate;

    private String category;

    private BigDecimal amount;

    private String remark;
}
