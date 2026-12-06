package com.huagong.erp.crm.customer;

import java.time.LocalDateTime;

public record ContactView(
        String id,
        String customerId,
        String name,
        String gender,
        String title,
        String phone,
        String mobile,
        String email,
        String wechat,
        Integer isPrimary,
        String remark,
        LocalDateTime createdAt
) {
}
