package com.huagong.erp.platform.tenant.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record TenantBillRequest(
        @NotNull(message = "账期开始日期不能为空") LocalDate periodStart,
        @NotNull(message = "账期结束日期不能为空") LocalDate periodEnd,
        @Size(max = 20) String plan,
        Integer seats,
        @Size(max = 500) String remark
) {
}
