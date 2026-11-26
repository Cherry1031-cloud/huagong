package com.huagong.erp.platform.system;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.number.entity.SysNumberRule;
import com.huagong.erp.platform.number.mapper.SysNumberRuleMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.file.root=target/test-files")
@AutoConfigureMockMvc
@Transactional(isolation = Isolation.READ_COMMITTED)
class PlatformSupportTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NumberRuleService numberRuleService;

    @Autowired
    private SysNumberRuleMapper numberRuleMapper;

    private String adminToken;

    @BeforeEach
    void loginAsAdmin() throws Exception {
        adminToken = login("admin", "Admin@123");
    }

    @Test
    void managesDictionariesAndInvalidatesCache() throws Exception {
        String type = "test_type_" + suffix();
        create("/api/v1/system/dict-types", Map.of(
                "type", type, "name", "测试字典", "status", 1));
        String itemId = create("/api/v1/system/dict-items", Map.of(
                "type", type, "label", "选项A", "value", "A", "sort", 1, "status", 1));

        assertThat(getRaw("/api/v1/system/dicts/" + type)).contains("选项A");

        mvc.perform(put("/api/v1/system/dict-items/" + itemId)
                        .header(AUTH, bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "type", type, "label", "选项B", "value", "A", "sort", 1, "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(getRaw("/api/v1/system/dicts/" + type)).contains("选项B");

        mvc.perform(delete("/api/v1/system/dict-items/" + itemId).header(AUTH, bearer()))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(delete("/api/v1/system/dict-types/"
                        + objectMapper.readTree(getRaw("/api/v1/system/dict-types?keyword=" + type))
                        .path("data").path("records").get(0).path("id").asText())
                        .header(AUTH, bearer()))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void generatesSequentialNumbersAndResetsByPeriod() throws Exception {
        String code = "TEST_NUM_" + suffix();
        create("/api/v1/system/number-rules", Map.of(
                "code", code, "name", "测试编号", "prefix", "T", "datePattern", "yyyyMMdd",
                "seqLength", 4, "resetCycle", "DAILY", "status", 1));

        String preview = getJson("/api/v1/system/number-rules/" + code + "/preview")
                .path("data").asText();
        assertThat(preview).startsWith("T").endsWith("0001");

        assertThat(numberRuleService.next(code)).endsWith("0001");
        assertThat(numberRuleService.next(code)).endsWith("0002");

        SysNumberRule rule = numberRuleMapper.selectOne(Wrappers.<SysNumberRule>lambdaQuery()
                .eq(SysNumberRule::getCode, code));
        rule.setCurrentPeriod("20000101");
        numberRuleMapper.updateById(rule);

        assertThat(numberRuleService.next(code)).endsWith("0001");
    }

    @Test
    void uploadsDownloadsAndDeletesFiles() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "hello.txt", MediaType.TEXT_PLAIN_VALUE,
                "hello".getBytes(StandardCharsets.UTF_8));

        String upload = mvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .header(AUTH, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String fileId = objectMapper.readTree(upload).path("data").path("id").asText();

        String content = mvc.perform(get("/api/v1/files/" + fileId).header(AUTH, bearer()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(content).isEqualTo("hello");

        mvc.perform(delete("/api/v1/files/" + fileId).header(AUTH, bearer()))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void recordsAuditLogAndServesLoginLogs() throws Exception {
        String code = "AUD_" + suffix();
        mvc.perform(post("/api/v1/system/depts")
                        .header(AUTH, bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "parentId", 100, "name", "审计部", "code", code,
                                "sort", 9, "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode records = getJson("/api/v1/system/audit-logs?module=dept&action=create&size=50")
                .path("data").path("records");
        boolean found = false;
        for (JsonNode record : records) {
            if (record.path("beforeJson").asText().contains(code)) {
                found = true;
                break;
            }
        }
        assertThat(found).isTrue();

        mvc.perform(get("/api/v1/system/login-logs")
                        .header(AUTH, bearer())
                        .param("current", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private String create(String url, Object body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private String getRaw(String url) throws Exception {
        return mvc.perform(get(url).header(AUTH, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private JsonNode getJson(String url) throws Exception {
        return objectMapper.readTree(getRaw(url));
    }

    private String bearer() {
        return "Bearer " + adminToken;
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
