package com.huagong.erp.platform.crm.followup.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Getter
@Setter
public class WorkLogQuery extends PageParam {

    /** Day to report on; defaults to today. */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dateFrom;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dateTo;

    private Long ownerId;

    private String type;

    private Long employeeId;

    private Long deptId;
}
