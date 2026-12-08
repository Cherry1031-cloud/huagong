package com.huagong.erp.platform.inventory.transfer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record TransferRequest(
        @NotNull(message = "调出仓库不能为空") Long fromWarehouseId,
        @NotNull(message = "调入仓库不能为空") Long toWarehouseId,
        Long fromLocationId,
        Long toLocationId,
        Long companyId,
        LocalDate bizDate,
        @Size(max = 500) String remark,
        @Valid @NotEmpty(message = "单据明细不能为空") List<TransferItemRequest> items
) {
}
