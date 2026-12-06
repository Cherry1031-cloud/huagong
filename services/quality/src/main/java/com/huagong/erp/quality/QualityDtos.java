package com.huagong.erp.quality;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class QualityDtos {

    private QualityDtos() {
    }

    public record InspectionRequest(
            @NotBlank @Size(max = 20) String inspectionType,
            Long productId,
            @NotBlank @Size(max = 200) String productName,
            @Size(max = 50) String batchNo,
            Long supplierId,
            Long purchaseOrderId,
            BigDecimal quantity,
            @Size(max = 500) String remark
    ) {
    }

    public record InspectionItemRequest(
            @NotBlank @Size(max = 100) String itemName,
            @Size(max = 200) String standard,
            @Size(max = 200) String resultValue,
            @NotBlank @Size(max = 10) String conclusion,
            @Size(max = 500) String remark
    ) {
    }

    public record InspectionItemsRequest(
            @NotEmpty List<InspectionItemRequest> items,
            @Size(max = 500) String conclusion
    ) {
    }

    public record InspectionItemView(
            String id, String itemName, String standard, String resultValue,
            String conclusion, String remark
    ) {
    }

    public record InspectionView(
            String id, String code, String inspectionType, String productId,
            String productName, String batchNo, String supplierId,
            String purchaseOrderId, BigDecimal quantity, String status,
            String inspectorId,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime inspectedAt,
            String conclusion, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            List<InspectionItemView> items
    ) {
    }

    public record CoaRequest(
            @NotNull Long lotId,
            @NotBlank @Size(max = 50) String code,
            @NotBlank String content
    ) {
    }

    public record CoaView(
            String id, String lotId, String code, String productName, String batchNo,
            String content, String status,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime issuedAt,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }

    public record MsdsRequest(
            Long productId,
            @NotBlank @Size(max = 200) String productName,
            @NotBlank @Size(max = 20) String version,
            @NotBlank String content
    ) {
    }

    public record MsdsView(
            String id, String productId, String productName, String version,
            String content, String status,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime updatedAt
    ) {
    }

    public record HazardCredentialRequest(
            @NotBlank @Size(max = 200) String holderName,
            @NotBlank @Size(max = 50) String credentialType,
            @NotBlank @Size(max = 50) String licenseNo,
            LocalDate validFrom,
            LocalDate validTo,
            @Size(max = 20) String status,
            @Size(max = 500) String remark
    ) {
    }

    public record HazardCredentialView(
            String id, String holderName, String credentialType, String licenseNo,
            LocalDate validFrom, LocalDate validTo, String status, long daysRemaining,
            boolean expiring, String remark,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt
    ) {
    }
}
