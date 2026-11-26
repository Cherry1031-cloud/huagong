package com.huagong.erp.platform.inventory.stock.dto;

import java.math.BigDecimal;

public record InventorySummary(BigDecimal totalQuantity, BigDecimal totalAmount) {
}
