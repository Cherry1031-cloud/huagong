package com.huagong.erp.platform.crm.customer.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class CustomerExportRow {

    @ExcelProperty("客户编号")
    private String code;

    @ExcelProperty("客户名称")
    private String name;

    @ExcelProperty("类型")
    private String type;

    @ExcelProperty("等级")
    private String level;

    @ExcelProperty("意向")
    private String intentLevel;

    @ExcelProperty("来源")
    private String source;

    @ExcelProperty("负责人")
    private String ownerName;

    @ExcelProperty("部门")
    private String deptName;

    @ExcelProperty("最后跟进人")
    private String lastFollowUpOwnerName;

    @ExcelProperty("最后跟进时间")
    private String lastFollowUpTime;

    @ExcelProperty("电话")
    private String phone;

    @ExcelProperty("邮箱")
    private String email;

    @ExcelProperty("地址")
    private String address;

    @ExcelProperty("信用额度")
    private BigDecimal creditLimit;

    @ExcelProperty("状态")
    private String statusText;

    @ExcelProperty("创建时间")
    private String createdAt;
}
