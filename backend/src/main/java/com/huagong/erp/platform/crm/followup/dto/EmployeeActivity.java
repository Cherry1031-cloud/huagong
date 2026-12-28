package com.huagong.erp.platform.crm.followup.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

/** One employee's activity for the chosen day. */
public record EmployeeActivity(
        @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
        String ownerName,
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String employeeNo,
        long followUpCount,
        long visitCount,
        long customerCount,
        long newCustomerCount,
        long contractCount,
        BigDecimal contractAmount,
        long approvalCount,
        long receiptCount,
        BigDecimal receiptAmount,
        long attendanceIssueCount,
        long leadFollowUpCount,
        long newLeadCount,
        String clockIn,
        String clockOut
) {
}
