package com.huagong.erp.platform.dataimport.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ColumnWidth(20)
public class ProductImportRow {

    @ExcelProperty("产品编号")
    private String code;

    @ExcelProperty("产品名称")
    private String name;

    @ExcelProperty("规格")
    private String spec;

    @ExcelProperty("分类")
    private String category;

    @ExcelProperty("单位")
    private String unit;

    @ExcelProperty("条码")
    private String barcode;

    @ExcelProperty("采购价")
    private String purchasePrice;

    @ExcelProperty("销售价")
    private String salePrice;

    @ExcelProperty("安全库存")
    private String safetyStock;

    @ExcelProperty("备注")
    private String remark;
}
