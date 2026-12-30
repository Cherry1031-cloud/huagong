package com.huagong.erp.platform.menu;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Ensures every active menu's view.<key> component exists in frontend elegant-router imports.ts views,
 * so dynamic route transform never silently drops a menu (regression for menu 1180 component typo).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MenuComponentIntegrityTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void everyMenuViewComponentExistsInFrontendViewsMap() throws Exception {
        Path importsFile = locateImportsTs();
        assertThat(importsFile).as("frontend/src/router/elegant/imports.ts must exist").isNotNull();
        String content = Files.readString(importsFile, StandardCharsets.UTF_8);
        String viewsBlock = content.substring(content.indexOf("export const views"));
        Set<String> viewKeys = new HashSet<>();
        var matcher = java.util.regex.Pattern.compile("(?m)^\\s*([A-Za-z0-9_-]+|\"[^\"]+\")\\s*:").matcher(viewsBlock);
        while (matcher.find()) {
            viewKeys.add(matcher.group(1).replace("\"", ""));
        }
        assertThat(viewKeys.size()).isGreaterThan(50);

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, route_name, component FROM sys_menu
                 WHERE type IN ('M', 'C') AND deleted_at IS NULL AND status = 1
                   AND component IS NOT NULL AND component <> ''
                """);
        Set<String> missing = new HashSet<>();
        for (Map<String, Object> row : rows) {
            String comp = String.valueOf(row.get("component"));
            for (String seg : comp.split("\\$")) {
                if (seg.startsWith("view.") && !viewKeys.contains(seg.substring(5))) {
                    missing.add("menu " + row.get("id") + " (" + row.get("route_name") + "): " + seg);
                }
            }
        }
        assertThat(missing).as("menus with view keys missing in imports.ts").isEmpty();
        assertThat(jdbc.queryForObject("SELECT component FROM sys_menu WHERE id = 1180", String.class))
                .isEqualTo("view.system_app-version");
    }

    @Test
    void adminUserRoutesIncludeAppVersionPageWithValidComponent() throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("userName", "admin", "password", "Admin@123"))))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String token = objectMapper.readTree(body).path("data").path("token").asText();

        String routeBody = mvc.perform(get("/api/v1/route/getUserRoutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode routes = objectMapper.readTree(routeBody).path("data").path("routes");
        Set<String> components = new HashSet<>();
        collectComponents(routes, components);
        assertThat(components).contains("view.system_app-version").doesNotContain("view.system_app_version");
    }

    private void collectComponents(JsonNode node, Set<String> out) {
        if (node == null || node.isNull()) return;
        if (node.isArray()) {
            node.forEach(child -> collectComponents(child, out));
            return;
        }
        if (node.isObject()) {
            if (node.hasNonNull("component")) out.add(node.get("component").asText());
            collectComponents(node.get("children"), out);
        }
    }

    private Path locateImportsTs() {
        Path cwd = Path.of("").toAbsolutePath();
        for (Path candidate : List.of(
                cwd.resolve("frontend/src/router/elegant/imports.ts"),
                cwd.resolve("../frontend/src/router/elegant/imports.ts"),
                cwd.resolve("../huagong/frontend/src/router/elegant/imports.ts"))) {
            if (Files.isRegularFile(candidate)) return candidate.normalize();
        }
        return null;
    }
}
