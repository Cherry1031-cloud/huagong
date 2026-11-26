package com.huagong.erp.platform.dataimport.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ColumnWidth(20)
public class OpeningStockImportRow {

    @ExcelProperty("仓库编码")
    private String warehouseCode;

    @ExcelProperty("仓库名称")
    private String warehouseName;

    @ExcelProperty("产品编号")
    private String productCode;

    @ExcelProperty("产品名称")
    private String productName;

    @ExcelProperty("数量")
    private String quantity;

    @ExcelProperty("批号")
    private String batchNo;

    @ExcelProperty("生产日期")
    private String productionDate;

    @ExcelProperty("到期日期")
    private String expiryDate;
}
