package com.huagong.erp.platform.tenant;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantUpgradeTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String platformToken;

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        platformToken = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void syncsNewPlatformDataIntoExistingTenant() throws Exception {
        String code = "u" + suffix();
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "升级租户_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Admin@123",
                "status", 1));
        long tenant = Long.parseLong(tenantId);

        long menuId = IdWorker.getId();
        jdbc.update("INSERT INTO sys_menu (id, tenant_id, parent_id, route_name, title, type, path, "
                        + "component, redirect, permission, icon, sort, visible, keep_alive, constant, status) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                menuId, 1, 6000, "finance_upgrade_probe", "升级探针", "C",
                "/finance/upgrade_probe", "view.finance_upgrade_probe", null,
                "fin:upgrade:query", null, 99, 1, 0, 0, 1);
        jdbc.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES (?,?,?)", 1, 1, menuId);

        jdbc.update("INSERT INTO sys_dict_type (id, tenant_id, type, name, status, remark) VALUES (?,?,?,?,?,?)",
                IdWorker.getId(), 1, "UPGRADE_PROBE", "升级探针类型", 1, null);
        jdbc.update("INSERT INTO sys_dict_item (id, tenant_id, type, label, value, sort, color, status, remark) "
                        + "VALUES (?,?,?,?,?,?,?,?,?)",
                IdWorker.getId(), 1, "UPGRADE_PROBE", "探针", "PROBE", 1, null, 1, null);
        jdbc.update("INSERT INTO sys_config (id, tenant_id, config_key, config_value, remark) VALUES (?,?,?,?,?)",
                IdWorker.getId(), 1, "upgrade.probe", "on", null);
        jdbc.update("INSERT INTO sys_number_rule (id, tenant_id, code, name, prefix, date_pattern, seq_length, "
                        + "reset_cycle, current_seq, current_period, status) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                IdWorker.getId(), 1, "UPGRADE_PROBE", "升级探针编号", "UP", "", 6, "NEVER", 0, "", 1);
        jdbc.update("INSERT INTO fin_account (id, tenant_id, code, name, category, direction, parent_id, level, "
                        + "status, remark) VALUES (?,?,?,?,?,?,?,?,?,?)",
                IdWorker.getId(), 1, "9999", "升级探针科目", "ASSET", "DEBIT", null, 1, 1, null);

        String syncResponse = mvc.perform(post("/api/v1/system/tenants/" + tenantId + "/sync")
                        .header(AUTH, "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        var result = objectMapper.readTree(syncResponse).path("data");
        assertThat(result.path("menusAdded").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(result.path("roleMenusAdded").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(result.path("accountsAdded").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(result.path("dictTypesAdded").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(result.path("dictItemsAdded").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(result.path("configsAdded").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(result.path("numberRulesAdded").asInt()).isGreaterThanOrEqualTo(1);

        assertThat(count("SELECT COUNT(*) FROM sys_menu WHERE tenant_id = ? AND route_name = 'finance_upgrade_probe'",
                tenant)).isEqualTo(1);
        assertThat(count("""
                SELECT COUNT(*) FROM sys_role_menu rm
                JOIN sys_menu m ON m.id = rm.menu_id
                WHERE rm.tenant_id = ? AND m.route_name = 'finance_upgrade_probe'
                """, tenant)).isGreaterThanOrEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM fin_account WHERE tenant_id = ? AND code = '9999'",
                tenant)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM sys_dict_type WHERE tenant_id = ? AND type = 'UPGRADE_PROBE'",
                tenant)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM sys_config WHERE tenant_id = ? AND config_key = 'upgrade.probe'",
                tenant)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM sys_number_rule WHERE tenant_id = ? AND code = 'UPGRADE_PROBE'",
                tenant)).isEqualTo(1);

        String tenantToken = login(code, "admin", "Admin@123");
        String routes = mvc.perform(get("/api/v1/route/getUserRoutes")
                        .header(AUTH, "Bearer " + tenantToken))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        assertThat(routes).contains("finance_upgrade_probe");

        jdbc.update("UPDATE sys_menu SET title = '升级探针V2' WHERE tenant_id = 1 AND id = ?", menuId);
        String fullResponse = mvc.perform(post("/api/v1/system/tenants/" + tenantId + "/sync/full")
                        .header(AUTH, "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        var full = objectMapper.readTree(fullResponse).path("data");
        assertThat(full.path("menusUpdated").asInt()).isGreaterThanOrEqualTo(1);
        var tenantMenu = jdbc.queryForMap(
                "SELECT title, status FROM sys_menu WHERE tenant_id = ? AND route_name = 'finance_upgrade_probe'",
                tenant);
        assertThat(tenantMenu.get("title")).isEqualTo("升级探针V2");

        jdbc.update("DELETE FROM sys_role_menu WHERE tenant_id = 1 AND menu_id = ?", menuId);
        jdbc.update("DELETE FROM sys_menu WHERE tenant_id = 1 AND id = ?", menuId);
        String disabledResponse = mvc.perform(post("/api/v1/system/tenants/" + tenantId + "/sync/full")
                        .header(AUTH, "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(disabledResponse).path("data").path("menusDisabled").asInt())
                .isGreaterThanOrEqualTo(1);
        var disabledMenu = jdbc.queryForMap(
                "SELECT status FROM sys_menu WHERE tenant_id = ? AND route_name = 'finance_upgrade_probe'",
                tenant);
        assertThat(((Number) disabledMenu.get("status")).intValue()).isZero();

        mvc.perform(post("/api/v1/system/tenants/" + tenantId + "/sync")
                        .header(AUTH, "Bearer " + platformToken))
                .andExpect(jsonPath("$.data.menusAdded").value(0))
                .andExpect(jsonPath("$.data.accountsAdded").value(0));
    }

    private int count(String sql, long tenantId) {
        Integer value = jdbc.queryForObject(sql, Integer.class, tenantId);
        return value == null ? 0 : value;
    }

    private String login(String tenantCode, String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password, "tenantCode", tenantCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
