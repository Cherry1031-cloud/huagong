package com.huagong.erp.identity.tenant;

import java.math.BigDecimal;

public record TableMigrationCheck(
        String table,
        long sourceRows,
        Long targetRows,
        BigDecimal sourceAmount,
        BigDecimal targetAmount,
        boolean ok
) {
}
