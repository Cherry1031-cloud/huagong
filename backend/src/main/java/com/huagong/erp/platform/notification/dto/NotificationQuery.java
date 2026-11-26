package com.huagong.erp.platform.notification.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NotificationQuery extends PageParam {

    private String type;

    private Integer readFlag;
}
