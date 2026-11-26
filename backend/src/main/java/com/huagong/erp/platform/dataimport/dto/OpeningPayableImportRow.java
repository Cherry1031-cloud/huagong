package com.huagong.erp.platform.dataimport.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ColumnWidth(20)
public class OpeningPayableImportRow {

    @ExcelProperty("供应商编码")
    private String supplierCode;

    @ExcelProperty("供应商名称")
    private String supplierName;

    @ExcelProperty("原采购单号")
    private String sourceNo;

    @ExcelProperty("应付金额")
    private String amount;

    @ExcelProperty("已付金额")
    private String paidAmount;

    @ExcelProperty("到期日期")
    private String dueDate;

    @ExcelProperty("备注")
    private String remark;
}
