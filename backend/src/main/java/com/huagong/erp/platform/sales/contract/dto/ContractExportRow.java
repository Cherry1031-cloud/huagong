package com.huagong.erp.platform.sales.contract.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class ContractExportRow {

    @ExcelProperty("合同编号")
    private String code;

    @ExcelProperty("合同主题")
    private String title;

    @ExcelProperty("客户")
    private String customerName;

    @ExcelProperty("状态")
    private String statusText;

    @ExcelProperty("含税总额")
    private BigDecimal totalAmount;

    @ExcelProperty("未税金额")
    private BigDecimal amountExclTax;

    @ExcelProperty("税额")
    private BigDecimal taxAmount;

    @ExcelProperty("成本")
    private BigDecimal costAmount;

    @ExcelProperty("毛利")
    private BigDecimal grossProfit;

    @ExcelProperty("负责人")
    private String ownerName;

    @ExcelProperty("签订日期")
    private String signDate;
}
