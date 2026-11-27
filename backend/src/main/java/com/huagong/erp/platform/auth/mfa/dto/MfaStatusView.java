package com.huagong.erp.platform.auth.mfa.dto;

import java.time.LocalDateTime;

public record MfaStatusView(boolean enabled, int recoveryCodesRemaining, LocalDateTime confirmedAt) {
}
