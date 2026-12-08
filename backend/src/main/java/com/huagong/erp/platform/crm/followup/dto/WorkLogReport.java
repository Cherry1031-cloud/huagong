package com.huagong.erp.platform.crm.followup.dto;

import com.huagong.erp.common.api.PageResult;

public record WorkLogReport(
        WorkLogSummary summary,
        PageResult<WorkLogView> records,
        java.util.List<EmployeeActivity> employees
) {
}
