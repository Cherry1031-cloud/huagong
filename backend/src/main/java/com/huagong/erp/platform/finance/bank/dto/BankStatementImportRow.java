package com.huagong.erp.platform.finance.bank.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@ColumnWidth(20)
public class BankStatementImportRow {

    @ExcelProperty("交易日期")
    private String transactionDate;

    @ExcelProperty("收支方向")
    private String direction;

    @ExcelProperty("金额")
    private BigDecimal amount;

    @ExcelProperty("对方单位")
    private String counterparty;

    @ExcelProperty("摘要")
    private String summary;
}
