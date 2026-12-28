package com.huagong.erp.platform.crm.followup.dto;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.platform.crm.lead.dto.LeadFollowView;

public record WorkLogReport(
        WorkLogSummary summary,
        PageResult<WorkLogView> records,
        java.util.List<EmployeeActivity> employees,
        java.util.List<LeadFollowView> leadFollowUps
) {
}
