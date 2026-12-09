package com.huagong.erp.platform.inventory.serial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("inv_serial_number")
public class InvSerialNumber extends BaseEntity {

    private Long companyId;

    private Long productId;

    private Long warehouseId;

    private String serialNo;

    private String batchNo;

    private String status;

    private Long stockInId;

    private Long stockOutId;

    private Long transferId;

    private Long stocktakeId;

    private Long customerId;

    private LocalDateTime inboundAt;

    private LocalDateTime outboundAt;
}
