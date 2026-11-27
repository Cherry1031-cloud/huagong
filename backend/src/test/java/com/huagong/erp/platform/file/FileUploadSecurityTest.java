package com.huagong.erp.platform.file;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FileUploadSecurityTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Y9Z2S8AAAAASUVORK5CYII=");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void rejectsExecutablesAndSpoofedImages() throws Exception {
        upload("evil.exe", "application/octet-stream", "MZ\u0000\u0000".getBytes())
                .andExpect(jsonPath("$.code").value("A0400"));

        upload("fake.png", "image/png", "not really an image".getBytes())
                .andExpect(jsonPath("$.code").value("A0400"));

        upload("script.svg", "image/svg+xml", "<svg/>".getBytes())
                .andExpect(jsonPath("$.code").value("A0400"));

        upload("noext", "application/octet-stream", PNG)
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    @Test
    void acceptsValidPngAndTextAndAddsDownloadHeaders() throws Exception {
        String pngResponse = upload("logo.png", "image/png", PNG)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(pngResponse).path("data").path("id").asText();

        mvc.perform(get("/api/v1/files/" + id).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "sandbox"));

        upload("notes.txt", "text/plain", "hello".getBytes())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private org.springframework.test.web.servlet.ResultActions upload(
            String name, String contentType, byte[] bytes) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", name, contentType, bytes);
        return mvc.perform(multipart("/api/v1/files").file(file).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk());
    }
}
