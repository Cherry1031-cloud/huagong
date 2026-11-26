package com.huagong.erp.platform.inventory.batch.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BatchQuery extends PageParam {

    private Long productId;

    private Long warehouseId;

    /**
     * EXPIRED: 已过期；EXPIRING: 30 天内到期；NORMAL: 正常/无到期日。
     */
    private String expiryStatus;
}
