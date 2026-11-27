package com.huagong.erp.platform.tenant.dto;

import java.math.BigDecimal;

public record TenantPlanView(
        String code,
        String name,
        BigDecimal monthlyPrice,
        int includedUsers,
        BigDecimal extraSeatPrice
) {
}
