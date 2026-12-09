package com.huagong.erp.platform.finance.ledger.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record VoucherRequest(
        @NotNull(message = "凭证日期不能为空") LocalDate voucherDate,
        Long companyId,
        @Size(max = 500) String remark,
        @Size(max = 20) String sourceType,
        @Valid @NotEmpty(message = "凭证分录不能为空") List<VoucherEntryRequest> entries
) {
}
