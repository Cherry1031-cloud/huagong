package com.huagong.erp.platform.sales.channel.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@ColumnWidth(20)
public class ChannelOrderImportRow {

    @ExcelProperty("渠道订单号")
    private String externalNo;

    @ExcelProperty("渠道")
    private String channel;

    @ExcelProperty("客户名称")
    private String customerName;

    @ExcelProperty("下单日期")
    private String orderDate;

    @ExcelProperty("商品名称")
    private String productName;

    @ExcelProperty("数量")
    private BigDecimal quantity;

    @ExcelProperty("单价")
    private BigDecimal unitPrice;
}
