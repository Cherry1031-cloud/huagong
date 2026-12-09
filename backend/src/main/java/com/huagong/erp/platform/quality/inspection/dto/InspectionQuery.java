package com.huagong.erp.platform.quality.inspection.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InspectionQuery extends PageParam {

    private String inspectionType;

    private String status;
}
