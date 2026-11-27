package com.huagong.erp.platform.integration.webhook.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class WebhookQuery extends PageParam {

    private Integer enabled;
}
