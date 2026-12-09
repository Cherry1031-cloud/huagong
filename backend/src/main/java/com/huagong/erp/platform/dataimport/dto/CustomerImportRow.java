package com.huagong.erp.platform.dataimport.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ColumnWidth(20)
public class CustomerImportRow {

    @ExcelProperty("客户编号")
    private String code;

    @ExcelProperty("客户名称")
    private String name;

    @ExcelProperty("简称")
    private String shortName;

    @ExcelProperty("类型")
    private String type;

    @ExcelProperty("电话")
    private String phone;

    @ExcelProperty("邮箱")
    private String email;

    @ExcelProperty("地址")
    private String address;

    @ExcelProperty("备注")
    private String remark;
}
