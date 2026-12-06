package com.huagong.erp.finance;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class FinanceDtos {

    private FinanceDtos() {
    }

    public record AccountRequest(
            @NotBlank @Size(max = 20) String code,
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 20) String category,
            @NotBlank @Size(max = 10) String direction,
            Long parentId,
            Integer level,
            Integer status,
            @Size(max = 500) String remark
    ) {
    }

    public record AccountView(
            String id, String code, String name, String category, String direction,
            String parentId, Integer level, Integer status, String remark
    ) {
    }

    public record ReceivableRequest(
            @NotNull Long customerId,
            @NotNull BigDecimal totalAmount,
            LocalDate dueDate,
            @Size(max = 30) String sourceType,
            Long sourceId,
            @Size(max = 50) String sourceNo,
            @Size(max = 500) String remark
    ) {
    }

    public record ReceivableView(
            String id, String sourceType, String sourceId, String sourceNo, String customerId,
            BigDecimal totalAmount, BigDecimal receivedAmount, LocalDate dueDate, String status,
            String remark, @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record ReceiptRequest(
            @NotNull BigDecimal amount,
            LocalDate receiptDate,
            @Size(max = 20) String method,
            @Size(max = 500) String remark
    ) {
    }

    public record PayableRequest(
            @NotNull Long purchaseOrderId,
            @NotBlank @Size(max = 50) String orderCode,
            @NotNull Long supplierId,
            @NotNull BigDecimal totalAmount,
            LocalDate dueDate,
            @Size(max = 500) String remark
    ) {
    }

    public record PayableView(
            String id, String purchaseOrderId, String orderCode, String supplierId,
            BigDecimal totalAmount, BigDecimal paidAmount, LocalDate dueDate, String status,
            String remark, @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record PaymentRequest(
            @NotNull BigDecimal amount,
            LocalDate payDate,
            @Size(max = 20) String method,
            @Size(max = 500) String remark
    ) {
    }

    public record InvoiceRequest(
            @NotBlank @Size(max = 10) String direction,
            @Size(max = 20) String invoiceType,
            @Size(max = 50) String invoiceCode,
            @NotBlank @Size(max = 50) String invoiceNo,
            @NotNull Long partnerId,
            @NotBlank @Size(max = 200) String partnerName,
            LocalDate invoiceDate,
            BigDecimal amountExclTax,
            BigDecimal taxRate,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            Long contractId,
            Long purchaseOrderId,
            @Size(max = 20) String status,
            @Size(max = 500) String remark
    ) {
    }

    public record InvoiceView(
            String id, String direction, String invoiceType, String invoiceCode, String invoiceNo,
            String partnerId, String partnerName, LocalDate invoiceDate, BigDecimal amountExclTax,
            BigDecimal taxRate, BigDecimal taxAmount, BigDecimal totalAmount, String contractId,
            String purchaseOrderId, String status, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record ExpenseItemRequest(
            LocalDate expenseDate,
            @Size(max = 50) String category,
            @NotNull BigDecimal amount,
            @Size(max = 255) String remark
    ) {
    }

    public record ExpenseRequest(
            @NotBlank @Size(max = 200) String title,
            LocalDate expenseDate,
            @Size(max = 100) String payee,
            @Size(max = 500) String remark,
            @NotEmpty List<ExpenseItemRequest> items
    ) {
    }

    public record ExpenseItemView(
            String id, LocalDate expenseDate, String category, BigDecimal amount, String remark
    ) {
    }

    public record ExpenseView(
            String id, String code, String applicantId, String title, LocalDate expenseDate,
            BigDecimal totalAmount, String status, String payee, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime submittedAt,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime approvedAt,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime paidAt,
            List<ExpenseItemView> items
    ) {
    }

    public record VoucherEntryRequest(
            @NotNull Long accountId,
            @Size(max = 255) String summary,
            BigDecimal debit,
            BigDecimal credit
    ) {
    }

    public record VoucherRequest(
            @NotNull LocalDate voucherDate,
            @Size(max = 50) String sourceType,
            Long sourceId,
            @Size(max = 50) String sourceNo,
            @Size(max = 500) String remark,
            @NotEmpty List<VoucherEntryRequest> entries
    ) {
    }

    public record VoucherEntryView(
            String id, Integer lineNo, String accountId, String accountCode, String accountName,
            String summary, BigDecimal debit, BigDecimal credit
    ) {
    }

    public record VoucherView(
            String id, String code, LocalDate voucherDate, String period, String status,
            String sourceType, String sourceId, String sourceNo, BigDecimal totalDebit,
            BigDecimal totalCredit, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime postedAt,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<VoucherEntryView> entries
    ) {
    }

    public record PeriodView(
            String id, String period, String status,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime closedAt
    ) {
    }

    public record TrialBalanceRow(
            String accountId, String code, String name, String category, String direction,
            BigDecimal debit, BigDecimal credit, BigDecimal balance
    ) {
    }

    public record PrepaymentRequest(
            @NotBlank @Size(max = 10) String direction,
            @NotNull Long partnerId,
            @NotBlank @Size(max = 200) String partnerName,
            @NotNull BigDecimal totalAmount,
            @Size(max = 500) String remark
    ) {
    }

    public record PrepaymentView(
            String id, String direction, String partnerId, String partnerName,
            BigDecimal totalAmount, BigDecimal usedAmount, BigDecimal refundedAmount,
            BigDecimal balance, String status, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record PrepaymentUsageRequest(
            @NotNull BigDecimal amount,
            @NotBlank @Size(max = 30) String bizType,
            Long bizId,
            @Size(max = 500) String remark
    ) {
    }

    public record RefundRequest(
            @NotBlank @Size(max = 30) String sourceType,
            Long sourceId,
            @NotNull Long partnerId,
            @NotBlank @Size(max = 200) String partnerName,
            @NotNull BigDecimal amount,
            @NotBlank @Size(max = 500) String reason,
            @Size(max = 500) String remark
    ) {
    }

    public record RefundView(
            String id, String code, String sourceType, String sourceId, String partnerId,
            String partnerName, BigDecimal amount, String reason, String status,
            String approvalInstanceId, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record EstimatedPayableRequest(
            @Size(max = 30) String sourceType,
            Long sourceId,
            Long purchaseOrderId,
            @Size(max = 50) String orderCode,
            @NotNull Long supplierId,
            @NotBlank @Size(max = 200) String supplierName,
            @NotNull BigDecimal amount,
            @Size(max = 500) String remark
    ) {
    }

    public record EstimatedOffsetRequest(
            @NotNull Long invoiceId,
            @NotNull BigDecimal amount,
            @Size(max = 500) String remark
    ) {
    }

    public record EstimatedPayableView(
            String id, String sourceType, String sourceId, String purchaseOrderId,
            String orderCode, String supplierId, String supplierName, BigDecimal amount,
            BigDecimal offsetAmount, BigDecimal balance, String status, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record InvoiceVerifyView(
            String invoiceId, String verifyStatus, String verifyRef, String verifyMessage,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime verifiedAt
    ) {
    }
}
