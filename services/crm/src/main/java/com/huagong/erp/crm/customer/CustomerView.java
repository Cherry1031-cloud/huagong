package com.huagong.erp.crm.customer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CustomerView(
        String id,
        String code,
        String name,
        String shortName,
        String type,
        String category,
        String level,
        String intentLevel,
        String source,
        String industry,
        String region,
        String ownerId,
        String deptId,
        String companyId,
        String phone,
        String email,
        String taxNo,
        String address,
        BigDecimal creditLimit,
        Integer status,
        String remark,
        LocalDateTime createdAt
) {
}
