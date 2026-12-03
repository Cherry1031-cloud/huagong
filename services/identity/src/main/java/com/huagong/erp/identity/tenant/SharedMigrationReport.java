package com.huagong.erp.identity.tenant;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.util.List;

/**
 * Dry-run / apply report for a SHARED-to-SCHEMA migration. Amounts are the
 * sum of every DECIMAL column for the tenant, used as a cross-check in
 * addition to row counts.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SharedMigrationReport(
        String tenantCode,
        long tenantId,
        String sourceSchema,
        String targetSchema,
        boolean dryRun,
        boolean success,
        String message,
        String sourceVersion,
        String targetVersion,
        int tables,
        long sourceRows,
        Long targetRows,
        BigDecimal sourceAmount,
        BigDecimal targetAmount,
        List<TableMigrationCheck> checks,
        List<String> warnings,
        List<String> errors,
        long elapsedMillis
) {
}
