package com.huagong.erp.platform.inventory.stocktake.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record StocktakeRequest(
        @NotNull(message = "仓库不能为空") Long warehouseId,
        Long locationId,
        Long companyId,
        LocalDate bizDate,
        @Size(max = 500) String remark,
        @Valid List<StocktakeItemRequest> items
) {
}
