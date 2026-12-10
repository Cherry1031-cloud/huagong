package com.huagong.erp.platform.finance.expense.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ExpenseQuery extends PageParam {

    private String status;

    private Long applicantId;

    private Long employeeId;

    private Long deptId;
}
