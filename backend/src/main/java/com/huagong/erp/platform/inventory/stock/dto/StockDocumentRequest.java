package com.huagong.erp.platform.inventory.stock.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record StockDocumentRequest(
        @NotNull(message = "仓库不能为空") Long warehouseId,
        Long customerId,
        Long locationId,
        Long companyId,
        LocalDate bizDate,
        @Size(max = 500) String remark,
        @Valid @NotEmpty(message = "单据明细不能为空") List<StockItemRequest> items
) {
}
