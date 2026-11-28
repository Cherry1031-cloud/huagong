package com.huagong.erp.platform.sales.quotation.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sal_quotation")
public class SalQuotation extends BaseEntity {

    private String code;

    private Long customerId;

    private String title;

    private String status;

    private LocalDate validUntil;

    private Long ownerId;

    private Long deptId;

    private Long companyId;

    private String currency;

    private BigDecimal taxRate;

    private BigDecimal amountExclTax;

    private BigDecimal taxAmount;

    private BigDecimal amountInclTax;

    private BigDecimal discountAmount;

    private BigDecimal freightAmount;

    private BigDecimal totalAmount;

    private BigDecimal costAmount;

    private BigDecimal grossProfit;

    private String paymentTerms;

    private String deliveryAddress;

    private String remark;

    private Long contractId;

    private LocalDateTime convertedAt;
}
