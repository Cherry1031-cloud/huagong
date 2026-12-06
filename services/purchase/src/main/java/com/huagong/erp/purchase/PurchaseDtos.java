package com.huagong.erp.purchase;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class PurchaseDtos {

    private PurchaseDtos() {
    }

    public record SupplierRequest(
            @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 50) String contact,
            @Size(max = 50) String phone,
            @Size(max = 100) String email,
            @Size(max = 500) String address,
            Integer status,
            @Size(max = 500) String remark
    ) {
    }

    public record SupplierView(
            String id, String code, String name, String contact, String phone, String email,
            String address, Integer status, String remark
    ) {
    }

    public record ItemRequest(
            @NotNull Long productId,
            @NotBlank @Size(max = 200) String productName,
            @Size(max = 20) String unit,
            @NotNull BigDecimal quantity,
            BigDecimal unitPrice,
            @Size(max = 255) String remark
    ) {
    }

    public record ItemView(
            String id, String productId, String productName, String unit,
            BigDecimal quantity, BigDecimal receivedQuantity, BigDecimal unitPrice,
            BigDecimal amount, String remark
    ) {
    }

    public record OrderRequest(
            @NotNull Long supplierId,
            LocalDate orderDate,
            LocalDate expectedDate,
            @Size(max = 500) String remark,
            @NotEmpty List<ItemRequest> items
    ) {
    }

    public record OrderView(
            String id, String code, String companyId, String supplierId, LocalDate orderDate,
            LocalDate expectedDate, String status, BigDecimal totalQuantity,
            BigDecimal totalAmount, String stockInId, String stockInCode, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<ItemView> items
    ) {
    }

    public record ReceiveLine(
            @NotNull Long itemId,
            @NotNull BigDecimal quantity
    ) {
    }

    public record ReceiveRequest(
            @NotNull Long warehouseId,
            List<ReceiveLine> lines
    ) {
    }

    public record ReturnRequest(
            @NotNull Long supplierId,
            Long purchaseOrderId,
            @NotNull Long warehouseId,
            LocalDate returnDate,
            @Size(max = 500) String remark,
            @NotEmpty List<ItemRequest> items
    ) {
    }

    public record ReturnView(
            String id, String code, String supplierId, String purchaseOrderId,
            String warehouseId, LocalDate returnDate, String status,
            BigDecimal totalQuantity, BigDecimal totalAmount, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<ItemView> items
    ) {
    }
}
