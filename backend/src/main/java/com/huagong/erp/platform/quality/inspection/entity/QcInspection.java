package com.huagong.erp.platform.quality.inspection.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("qc_inspection")
public class QcInspection extends BaseEntity {

    private Long companyId;

    private String code;

    private String inspectionType;

    private Long productId;

    private String productName;

    private String batchNo;

    private Long supplierId;

    private Long purchaseOrderId;

    private BigDecimal quantity;

    private BigDecimal sampleSize;

    private BigDecimal aql;

    private BigDecimal acceptanceNumber;

    private String status;

    private Long inspectorId;

    private LocalDateTime inspectedAt;

    private String conclusion;

    private String remark;
}
