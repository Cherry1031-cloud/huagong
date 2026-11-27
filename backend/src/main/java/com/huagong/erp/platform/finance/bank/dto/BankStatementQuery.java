package com.huagong.erp.platform.finance.bank.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class BankStatementQuery extends PageParam {

    private Long bankAccountId;

    private String status;

    private LocalDate from;

    private LocalDate to;
}
