package com.huagong.erp.platform.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InventoryMasterDataTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void managesProducts() throws Exception {
        String name = "产品_" + suffix();
        String response = mvc.perform(post("/api/v1/inventory/products")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "spec", "25kg/袋",
                                "category", "原料",
                                "unit", "袋",
                                "purchasePrice", new BigDecimal("100"),
                                "salePrice", new BigDecimal("150"),
                                "safetyStock", new BigDecimal("10"),
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = objectMapper.readTree(response).path("data").asText();

        JsonNode page = productPage(name);
        assertThat(page.path("data").path("total").asInt()).isEqualTo(1);
        JsonNode product = page.path("data").path("records").get(0);
        assertThat(product.path("code").asText()).startsWith("CP");
        assertThat(product.path("id").asText()).isEqualTo(id);

        mvc.perform(put("/api/v1/inventory/products/" + id)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name + "-改",
                                "unit", "袋",
                                "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(delete("/api/v1/inventory/products/" + id)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(productPage(name).path("data").path("total").asInt()).isZero();
    }

    @Test
    void managesWarehousesAndRejectsDuplicateCode() throws Exception {
        String code = "WH_" + suffix();
        String response = mvc.perform(post("/api/v1/inventory/warehouses")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "测试仓库",
                                "manager", "张三",
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = objectMapper.readTree(response).path("data").asText();

        mvc.perform(post("/api/v1/inventory/warehouses")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code, "name", "重复仓库", "status", 1))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(put("/api/v1/inventory/warehouses/" + id)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code, "name", "测试仓库-改", "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode page = getJson("/api/v1/inventory/warehouses?keyword=" + code);
        assertThat(page.path("data").path("records").get(0).path("name").asText())
                .isEqualTo("测试仓库-改");

        mvc.perform(delete("/api/v1/inventory/warehouses/" + id)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode productPage(String keyword) throws Exception {
        String response = mvc.perform(get("/api/v1/inventory/products")
                        .header(AUTH, "Bearer " + token)
                        .param("keyword", keyword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
