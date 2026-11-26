package com.huagong.erp.common.api;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

/**
 * Common pagination query, matching Soybean Admin's { current, size } params.
 */
@Getter
@Setter
public class PageParam {

    @Min(value = 1, message = "current 必须大于 0")
    private long current = 1;

    @Min(value = 1, message = "size 必须大于 0")
    @Max(value = 200, message = "size 不能超过 200")
    private long size = 10;

    private String keyword;

    public <T> Page<T> toPage() {
        return new Page<>(current, size);
    }
}
