package com.huagong.erp.sales;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.huagong.erp.sales.document.LineItemRequest;
import com.huagong.erp.sales.document.LineItemView;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class SalesDtos {

    private SalesDtos() {
    }

    public record QuotationRequest(
            @NotNull Long customerId,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 20) String status,
            LocalDate validUntil,
            @Size(max = 10) String currency,
            BigDecimal taxRate,
            BigDecimal discountAmount,
            BigDecimal freightAmount,
            @Size(max = 255) String paymentTerms,
            @Size(max = 255) String deliveryAddress,
            @Size(max = 1000) String remark,
            @NotEmpty List<LineItemRequest> items
    ) {
    }

    public record QuotationView(
            String id, String companyId, String code, String customerId, String title,
            String status, LocalDate validUntil, String ownerId, String currency,
            BigDecimal taxRate, BigDecimal amountExclTax, BigDecimal taxAmount,
            BigDecimal amountInclTax, BigDecimal discountAmount, BigDecimal freightAmount,
            BigDecimal totalAmount, BigDecimal costAmount, BigDecimal grossProfit,
            String paymentTerms, String deliveryAddress, String remark, String contractId,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime convertedAt,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<LineItemView> items
    ) {
    }

    public record ContractRequest(
            @NotNull Long customerId,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 20) String type,
            @Size(max = 20) String status,
            LocalDate signDate,
            LocalDate startDate,
            LocalDate endDate,
            @Size(max = 10) String currency,
            BigDecimal taxRate,
            BigDecimal discountAmount,
            BigDecimal freightAmount,
            @Size(max = 255) String paymentTerms,
            @Size(max = 255) String deliveryAddress,
            LocalDate deliveryDate,
            @Size(max = 1000) String remark,
            @NotEmpty List<LineItemRequest> items
    ) {
    }

    public record ContractView(
            String id, String companyId, String code, String customerId, String title,
            String type, String status, LocalDate signDate, LocalDate startDate,
            LocalDate endDate, String ownerId, String currency, BigDecimal taxRate,
            BigDecimal amountExclTax, BigDecimal taxAmount, BigDecimal amountInclTax,
            BigDecimal discountAmount, BigDecimal freightAmount, BigDecimal totalAmount,
            BigDecimal costAmount, BigDecimal deliveredCostAmount, BigDecimal grossProfit,
            String paymentTerms, String deliveryAddress, LocalDate deliveryDate,
            String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<LineItemView> items
    ) {
    }

    public record DeliveryRequest(
            @NotNull Long contractId,
            @NotNull Long warehouseId,
            LocalDate deliveryDate,
            @Size(max = 500) String remark,
            @NotEmpty List<LineItemRequest> items
    ) {
    }

    public record DeliveryView(
            String id, String code, String contractId, String warehouseId,
            LocalDate deliveryDate, String status, BigDecimal totalQuantity,
            BigDecimal totalAmount, BigDecimal totalCost, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<LineItemView> items
    ) {
    }

    public record ReturnRequest(
            @NotNull Long customerId,
            Long contractId,
            @NotNull Long warehouseId,
            LocalDate returnDate,
            @Size(max = 255) String reason,
            @Size(max = 500) String remark,
            @NotEmpty List<LineItemRequest> items
    ) {
    }

    public record ReturnView(
            String id, String code, String customerId, String contractId, String warehouseId,
            LocalDate returnDate, String status, BigDecimal totalQuantity,
            BigDecimal totalAmount, String reason, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<LineItemView> items
    ) {
    }

    public record AfterSaleRequest(
            Long customerId,
            Long contractId,
            @Size(max = 20) String type,
            @Size(max = 20) String status,
            @Size(max = 1000) String description,
            @Size(max = 1000) String resolution
    ) {
    }

    public record AfterSaleView(
            String id, String companyId, String ticketNo, String customerId, String contractId,
            String type, String status, String description, String resolution,
            String ownerId,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record PaymentPlanRequest(
            Integer seq,
            @NotNull LocalDate planDate,
            BigDecimal ratio,
            BigDecimal amount,
            @Size(max = 500) String remark
    ) {
    }

    public record PaymentPlanView(
            String id, String contractId, Integer seq, LocalDate planDate, BigDecimal ratio,
            BigDecimal amount, BigDecimal receivedAmount, String status, String remark
    ) {
    }

    public record PricePolicyRequest(
            @NotBlank @Size(max = 100) String name,
            Long customerId,
            Long productId,
            BigDecimal discountRate,
            BigDecimal minQuantity,
            Integer priority,
            LocalDate startDate,
            LocalDate endDate,
            Integer status,
            @Size(max = 500) String remark
    ) {
    }

    public record PricePolicyView(
            String id, String name, String customerId, String productId,
            BigDecimal discountRate, BigDecimal minQuantity, Integer priority,
            LocalDate startDate, LocalDate endDate, Integer status, String remark
    ) {
    }
}
