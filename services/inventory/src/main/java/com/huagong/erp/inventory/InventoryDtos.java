package com.huagong.erp.inventory;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record ProductRequest(
            @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 100) String spec,
            @Size(max = 50) String category,
            @Size(max = 20) String unit,
            @Size(max = 100) String barcode,
            BigDecimal purchasePrice,
            BigDecimal salePrice,
            BigDecimal safetyStock,
            Integer status,
            @Size(max = 500) String remark
    ) {
    }

    public record ProductView(
            String id, String code, String name, String spec, String category, String unit,
            String barcode, BigDecimal purchasePrice, BigDecimal salePrice,
            BigDecimal safetyStock, Integer status, String remark
    ) {
    }

    public record WarehouseRequest(
            @Size(max = 50) String code,
            @NotBlank @Size(max = 100) String name,
            @Size(max = 255) String address,
            @Size(max = 64) String manager,
            @Size(max = 32) String phone,
            Integer status,
            @Size(max = 500) String remark
    ) {
    }

    public record WarehouseView(
            String id, String code, String name, String address, String manager, String phone,
            Integer status, String remark
    ) {
    }

    public record LocationRequest(
            @NotNull Long warehouseId,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 100) String name,
            Integer status,
            @Size(max = 500) String remark
    ) {
    }

    public record LocationView(
            String id, String warehouseId, String code, String name, Integer status,
            String remark
    ) {
    }

    public record StockItemRequest(
            @NotNull Long productId,
            @NotBlank @Size(max = 200) String productName,
            @Size(max = 50) String batchNo,
            LocalDate productionDate,
            LocalDate expiryDate,
            @Size(max = 20) String unit,
            @NotNull BigDecimal quantity,
            BigDecimal unitPrice,
            @Size(max = 255) String remark
    ) {
    }

    public record StockItemView(
            String id, String productId, String productName, String batchNo,
            LocalDate productionDate, LocalDate expiryDate, String unit,
            BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount, String remark
    ) {
    }

    public record StockInRequest(
            @NotNull Long warehouseId,
            LocalDate bizDate,
            @Size(max = 500) String remark,
            @NotEmpty List<StockItemRequest> items
    ) {
    }

    public record StockInView(
            String id, String code, String warehouseId, LocalDate bizDate, String status,
            BigDecimal totalQuantity, BigDecimal totalAmount, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<StockItemView> items
    ) {
    }

    public record StockOutRequest(
            @NotNull Long warehouseId,
            LocalDate bizDate,
            @Size(max = 500) String remark,
            @NotEmpty List<StockItemRequest> items
    ) {
    }

    public record StockOutView(
            String id, String code, String warehouseId, LocalDate bizDate, String status,
            BigDecimal totalQuantity, BigDecimal totalAmount, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<StockItemView> items
    ) {
    }

    public record TransferRequest(
            @NotNull Long fromWarehouseId,
            @NotNull Long toWarehouseId,
            LocalDate bizDate,
            @Size(max = 500) String remark,
            @NotEmpty List<StockItemRequest> items
    ) {
    }

    public record TransferView(
            String id, String code, String fromWarehouseId, String toWarehouseId,
            LocalDate bizDate, String status, BigDecimal totalQuantity, BigDecimal totalAmount,
            String remark, @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<StockItemView> items
    ) {
    }

    public record StocktakeItemRequest(
            @NotNull Long productId,
            @NotBlank @Size(max = 200) String productName,
            @Size(max = 20) String unit,
            @NotNull BigDecimal actualQty,
            BigDecimal unitPrice,
            @Size(max = 255) String remark
    ) {
    }

    public record StocktakeRequest(
            @NotNull Long warehouseId,
            LocalDate bizDate,
            @Size(max = 500) String remark,
            @NotEmpty List<StocktakeItemRequest> items
    ) {
    }

    public record StocktakeView(
            String id, String code, String warehouseId, LocalDate bizDate, String status,
            BigDecimal totalQuantity, BigDecimal diffQuantity, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<StocktakeItemView> items
    ) {
    }

    public record StocktakeItemView(
            String id, String productId, String productName, String unit,
            BigDecimal bookQty, BigDecimal actualQty, BigDecimal diffQty,
            BigDecimal unitPrice, String remark
    ) {
    }

    public record InventoryView(
            String id, String productId, String productCode, String productName, String spec,
            String unit, String warehouseId, String warehouseName, BigDecimal quantity,
            BigDecimal safetyStock
    ) {
    }

    public record TransactionView(
            String id, String productId, String productName, String warehouseId,
            String warehouseName, String bizType, String bizId, String bizNo, String batchNo,
            LocalDate expiryDate, String direction, BigDecimal quantity, BigDecimal beforeQty,
            BigDecimal afterQty, BigDecimal unitPrice,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime occurredAt
    ) {
    }

    public record BatchView(
            String id, String productId, String productName, String warehouseId,
            String batchNo, LocalDate productionDate, LocalDate expiryDate, BigDecimal quantity
    ) {
    }

    public record SerialRequest(
            @NotNull Long productId,
            @NotNull Long warehouseId,
            @Size(max = 50) String batchNo,
            @NotBlank @Size(max = 100) String serialNo,
            @Size(max = 20) String status,
            @Size(max = 20) String sourceBizType,
            Long sourceBizId
    ) {
    }

    public record SerialView(
            String id, String productId, String warehouseId, String batchNo, String serialNo,
            String status, String sourceBizType, String sourceBizId,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }
}
