package com.huagong.erp.common.api;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PageParamTest {

    @Test
    void defaultsMatchTheFrontendContract() {
        PageParam param = new PageParam();

        assertThat(param.getCurrent()).isEqualTo(1);
        assertThat(param.getSize()).isEqualTo(10);
    }

    @Test
    void convertsToMybatisPage() {
        PageParam param = new PageParam();
        param.setCurrent(3);
        param.setSize(50);

        Page<Object> page = param.toPage();

        assertThat(page.getCurrent()).isEqualTo(3);
        assertThat(page.getSize()).isEqualTo(50);
    }
}
