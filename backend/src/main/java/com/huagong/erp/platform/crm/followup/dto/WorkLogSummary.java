package com.huagong.erp.platform.crm.followup.dto;

import java.time.LocalDate;

public record WorkLogSummary(
        LocalDate date,
        long followUpCount,
        long visitCount,
        long customerCount,
        long highIntentCustomerCount,
        long newCustomerCount
) {
}
