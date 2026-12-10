package com.huagong.erp.platform.finance.invoice.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;
import com.huagong.erp.platform.hr.employee.service.EmployeeSnapshot;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("fin_invoice")
public class FinInvoice extends BaseEntity implements EmployeeSnapshot {

    private Long companyId;

    private Long createdBy;
    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long employeeDeptId;

    private String direction;

    private String invoiceType;

    private String currency;

    private BigDecimal exchangeRate;

    private String invoiceCode;

    private String invoiceNo;

    private Long partnerId;

    private String partnerName;

    private LocalDate invoiceDate;

    private BigDecimal amountExclTax;

    private BigDecimal taxRate;

    private BigDecimal taxAmount;

    private BigDecimal totalAmount;

    private BigDecimal baseAmountExclTax;

    private BigDecimal baseTaxAmount;

    private BigDecimal baseTotalAmount;

    private Long contractId;

    private Long redOfId;

    private Long purchaseOrderId;

    private String status;

    private String remark;
}
