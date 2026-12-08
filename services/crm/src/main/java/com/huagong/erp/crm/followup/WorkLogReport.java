package com.huagong.erp.crm.followup;

import com.huagong.erp.common.api.PageResult;

public record WorkLogReport(
        WorkLogSummary summary,
        PageResult<WorkLogView> records
) {
}
