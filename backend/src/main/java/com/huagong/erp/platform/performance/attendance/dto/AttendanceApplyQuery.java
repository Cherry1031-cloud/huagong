package com.huagong.erp.platform.performance.attendance.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AttendanceApplyQuery extends PageParam {

    private String status;

    private String applyType;

    private String month;

    private Long userId;
}
