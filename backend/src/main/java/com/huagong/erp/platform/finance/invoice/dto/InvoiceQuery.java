package com.huagong.erp.platform.finance.invoice.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class InvoiceQuery extends PageParam {

    private String direction;

    private String status;

    private Long partnerId;

    private LocalDate from;

    private LocalDate to;

    private Long employeeId;

    private Long deptId;
}
