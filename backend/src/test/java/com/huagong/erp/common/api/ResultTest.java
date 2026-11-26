package com.huagong.erp.common.api;

import com.huagong.erp.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ResultTest {

    @Test
    void successUsesTheFrontendSuccessCode() {
        Result<String> result = Result.success("ok");

        assertThat(result.getCode()).isEqualTo("0000");
        assertThat(result.getMessage()).isEqualTo("成功");
        assertThat(result.getData()).isEqualTo("ok");
    }

    @Test
    void failureCarriesTheErrorCodeAndMessage() {
        Result<Void> result = Result.fail(ErrorCode.NOT_FOUND);

        assertThat(result.getCode()).isEqualTo("A0404");
        assertThat(result.getMessage()).isEqualTo("资源不存在");
        assertThat(result.getData()).isNull();
    }
}
