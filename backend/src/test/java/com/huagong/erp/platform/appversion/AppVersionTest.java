package com.huagong.erp.platform.appversion;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AppVersionTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void exposesAndroidVersionMetadataWithoutAuth() throws Exception {
        mvc.perform(get("/api/v1/public/app-version/android"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.versionCode").isNumber())
                .andExpect(jsonPath("$.data.versionName").isString())
                .andExpect(jsonPath("$.data.downloadUrl").isString());
    }
}
