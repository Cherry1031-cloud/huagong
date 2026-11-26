package com.huagong.erp.platform.system;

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

import java.util.List;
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
class SystemManageControllerTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    @BeforeEach
    void loginAsAdmin() throws Exception {
        adminToken = login("admin", "Admin@123");
    }

    @Test
    void managesDepartments() throws Exception {
        String code = "D_" + suffix();
        String id = create("/api/v1/system/depts", Map.of(
                "parentId", 100, "name", "测试部", "code", code,
                "leader", "张三", "sort", 9, "status", 1));

        assertThat(getRaw("/api/v1/system/depts/tree")).contains(code);

        mvc.perform(put("/api/v1/system/depts/" + id)
                        .header(AUTH, bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "parentId", 100, "name", "测试部-改", "code", code,
                                "leader", "张三", "sort", 9, "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(getRaw("/api/v1/system/depts/tree")).contains("测试部-改");

        mvc.perform(delete("/api/v1/system/depts/" + id).header(AUTH, bearer()))
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(getRaw("/api/v1/system/depts/tree")).doesNotContain(code);
    }

    @Test
    void managesUserLifecycle() throws Exception {
        String username = "u_" + suffix();
        String id = create("/api/v1/system/users", Map.of(
                "username", username,
                "password", "Passw0rd!",
                "realName", "测试用户",
                "deptId", 101,
                "postId", 202,
                "status", 1,
                "roleIds", List.of(4)));

        mvc.perform(get("/api/v1/system/users")
                        .header(AUTH, bearer())
                        .param("keyword", username)
                        .param("current", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.records[0].username").value(username))
                .andExpect(jsonPath("$.data.records[0].roles[0].code").value("R_SALES"));

        mvc.perform(put("/api/v1/system/users/" + id + "/password")
                        .header(AUTH, bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("password", "NewPassw0rd!"))))
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(login(username, "NewPassw0rd!")).isNotBlank();

        mvc.perform(put("/api/v1/system/users/" + id + "/status")
                        .header(AUTH, bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", "NewPassw0rd!"))))
                .andExpect(jsonPath("$.code").value("A0403"));

        mvc.perform(delete("/api/v1/system/users/" + id).header(AUTH, bearer()))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void managesRolesMenusAndDataScope() throws Exception {
        String roleCode = "R_TEST_" + suffix();
        String roleId = create("/api/v1/system/roles", Map.of(
                "code", roleCode, "name", "测试角色", "dataScope", "SELF",
                "sort", 9, "status", 1, "remark", "test"));

        mvc.perform(put("/api/v1/system/roles/" + roleId + "/menus")
                        .header(AUTH, bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ids", List.of(1100, 1200)))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode role = getJson("/api/v1/system/roles/" + roleId);
        assertThat(role.path("data").path("menuIds").toString()).contains("1100", "1200");

        mvc.perform(put("/api/v1/system/roles/" + roleId + "/data-scope")
                        .header(AUTH, bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "dataScope", "CUSTOM", "deptIds", List.of(101)))))
                .andExpect(jsonPath("$.code").value("0000"));

        role = getJson("/api/v1/system/roles/" + roleId);
        assertThat(role.path("data").path("dataScope").asText()).isEqualTo("CUSTOM");
        assertThat(role.path("data").path("deptIds").toString()).contains("101");

        String routeName = "test_menu_" + suffix();
        String menuId = create("/api/v1/system/menus", Map.ofEntries(
                Map.entry("parentId", 1000),
                Map.entry("routeName", routeName),
                Map.entry("title", "测试菜单"),
                Map.entry("type", "C"),
                Map.entry("path", "/system/test"),
                Map.entry("component", "view.manage_menu"),
                Map.entry("sort", 9),
                Map.entry("visible", 1),
                Map.entry("keepAlive", 1),
                Map.entry("constant", 0),
                Map.entry("status", 1)));

        assertThat(getRaw("/api/v1/system/menus/tree")).contains(routeName);

        mvc.perform(delete("/api/v1/system/menus/" + menuId).header(AUTH, bearer()))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(delete("/api/v1/system/roles/" + roleId).header(AUTH, bearer()))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void changesOwnPasswordAndInvalidatesOldOne() throws Exception {
        String username = "pwd_" + suffix();
        create("/api/v1/system/users", Map.of(
                "username", username,
                "password", "Passw0rd!",
                "realName", "改密用户",
                "deptId", 101,
                "postId", 202,
                "status", 1,
                "roleIds", List.of(4)));

        String token = login(username, "Passw0rd!");

        mvc.perform(put("/api/v1/auth/password")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "Passw0rd!",
                                "newPassword", "NewPassw0rd!"))))
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(login(username, "NewPassw0rd!")).isNotBlank();

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", "Passw0rd!"))))
                .andExpect(jsonPath("$.code").value("A0401"));
    }

    @Test
    void salesUserCannotManageAccounts() throws Exception {
        String salesToken = login("sales01", "Admin@123");

        mvc.perform(get("/api/v1/system/users")
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0403"));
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
