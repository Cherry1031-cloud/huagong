package com.huagong.erp.platform.dataimport.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ColumnWidth(20)
public class OpeningReceivableImportRow {

    @ExcelProperty("客户编码")
    private String customerCode;

    @ExcelProperty("客户名称")
    private String customerName;

    @ExcelProperty("原合同编号")
    private String sourceNo;

    @ExcelProperty("应收金额")
    private String amount;

    @ExcelProperty("已收金额")
    private String receivedAmount;

    @ExcelProperty("到期日期")
    private String dueDate;

    @ExcelProperty("备注")
    private String remark;
}
