package com.huagong.erp.platform.finance.invoice.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class InvoiceReconExportRow {

    @ExcelProperty("合同编号")
    private String contractCode;

    @ExcelProperty("合同标题")
    private String contractTitle;

    @ExcelProperty("客户")
    private String customerName;

    @ExcelProperty("合同金额")
    private BigDecimal contractAmount;

    @ExcelProperty("已开票")
    private BigDecimal invoicedAmount;

    @ExcelProperty("未开票")
    private BigDecimal uninvoicedAmount;

    @ExcelProperty("已收款")
    private BigDecimal receivedAmount;

    @ExcelProperty("合同未收")
    private BigDecimal outstandingAmount;

    @ExcelProperty("开票未收")
    private BigDecimal invoiceOutstandingAmount;

    @ExcelProperty("发票数")
    private Integer invoiceCount;

    @ExcelProperty("对账状态")
    private String statusText;
}
