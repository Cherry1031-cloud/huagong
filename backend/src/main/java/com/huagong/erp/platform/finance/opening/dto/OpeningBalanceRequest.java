package com.huagong.erp.platform.finance.opening.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record OpeningBalanceRequest(
        @NotNull(message = "年度不能为空")
        @Min(value = 2000, message = "年度不合法")
        @Max(value = 2100, message = "年度不合法")
        Integer year,
        Long companyId,
        @Valid List<OpeningBalanceEntryRequest> entries
) {
}
