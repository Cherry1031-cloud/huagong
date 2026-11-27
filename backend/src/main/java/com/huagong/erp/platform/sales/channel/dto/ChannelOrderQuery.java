package com.huagong.erp.platform.sales.channel.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChannelOrderQuery extends PageParam {

    private String channel;

    private String status;
}
