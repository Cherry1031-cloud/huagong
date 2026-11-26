package com.huagong.erp.common.exception;

import com.huagong.erp.common.api.Result;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void mapsBusinessExceptionToItsStatusAndCode() throws Exception {
        mvc.perform(get("/test/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("A0409"))
                .andExpect(jsonPath("$.message").value("客户编号已存在"));
    }

    @Test
    void hidesUnexpectedExceptionDetails() throws Exception {
        mvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("B0500"))
                .andExpect(jsonPath("$.message").value("系统繁忙，请稍后重试"));
    }

    @RestController
    static class TestController {

        @GetMapping("/test/conflict")
        Result<Void> conflict() {
            throw BizException.conflict("客户编号已存在");
        }

        @GetMapping("/test/boom")
        Result<Void> boom() {
            throw new IllegalStateException("boom");
        }
    }
}
