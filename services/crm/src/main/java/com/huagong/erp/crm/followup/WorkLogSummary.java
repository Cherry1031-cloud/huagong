package com.huagong.erp.crm.followup;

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
