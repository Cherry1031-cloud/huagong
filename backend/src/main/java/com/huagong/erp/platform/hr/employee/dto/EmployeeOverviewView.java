package com.huagong.erp.platform.hr.employee.dto;

import java.math.BigDecimal;

public record EmployeeOverviewView(
        String employeeNo,
        String employeeName,
        String deptName,
        String username,
        long customerCount,
        long leadCount,
        long contractCount,
        BigDecimal contractAmount,
        long quotationCount,
        long deliveryCount,
        long salesReturnCount,
        long afterSaleCount,
        BigDecimal receiptAmount,
        BigDecimal commissionAmount,
        long purchaseOrderCount,
        long purchaseReturnCount,
        BigDecimal expenseAmount,
        long approvalCount,
        long payrollCount
) {
}
