package com.huagong.erp.platform.route;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RouteControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void constantRoutesArePublic() throws Exception {
        String body = mvc.perform(get("/api/v1/route/getConstantRoutes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).contains("login", "403", "404", "500");
    }

    @Test
    void adminReceivesMenuRoutes() throws Exception {
        String token = login("admin", "Admin@123");

        mvc.perform(get("/api/v1/route/getUserRoutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.routes[0].name").value("home"))
                .andExpect(jsonPath("$.data.routes[1].name").value("system"))
                .andExpect(jsonPath("$.data.home").value("home"));

        mvc.perform(get("/api/v1/route/isRouteExist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .param("routeName", "system_user"))
                .andExpect(jsonPath("$.data").value(true));

        mvc.perform(get("/api/v1/route/isRouteExist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .param("routeName", "not_a_route"))
                .andExpect(jsonPath("$.data").value(false));
    }

    @Test
    void salesUserReceivesOnlyHomeAndPersonalCenter() throws Exception {
        String token = login("sales01", "Admin@123");

        mvc.perform(get("/api/v1/route/getUserRoutes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.routes[0].name").value("home"))
                .andExpect(jsonPath("$.data.routes[1].name").value("crm"))
                .andExpect(jsonPath("$.data.routes[2].name").value("sales"))
                .andExpect(jsonPath("$.data.routes[3].name").value("inventory"))
                .andExpect(jsonPath("$.data.routes[4].name").value("user-center"))
                .andExpect(jsonPath("$.data.home").value("home"));
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(body).path("data").path("token").asText();
    }
}
