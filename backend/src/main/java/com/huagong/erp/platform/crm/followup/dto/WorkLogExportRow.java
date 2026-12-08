package com.huagong.erp.platform.crm.followup.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class WorkLogExportRow {

    @ExcelProperty("日期")
    private String date;

    @ExcelProperty("时间")
    private String time;

    @ExcelProperty("员工")
    private String ownerName;

    @ExcelProperty("客户")
    private String customerName;

    @ExcelProperty("等级")
    private String customerLevel;

    @ExcelProperty("意向")
    private String customerIntent;

    @ExcelProperty("方式")
    private String type;

    @ExcelProperty("跟进内容")
    private String content;

    @ExcelProperty("下次跟进")
    private String nextTime;
}
