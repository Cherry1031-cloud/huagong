package com.huagong.erp.platform.finance.bank.dto;

public record BankSyncResult(
        int imported,
        int skipped,
        String message
) {
}
