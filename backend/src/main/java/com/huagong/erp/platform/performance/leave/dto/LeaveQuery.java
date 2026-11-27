package com.huagong.erp.platform.performance.leave.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LeaveQuery extends PageParam {

    private String status;

    private Long userId;

    private String month;
}
