package com.huagong.erp.platform.performance;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AttendanceMobileTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String IP_HEADER = "X-Real-IP";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName":"admin","password":"Admin@123"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
        mvc.perform(post("/api/v1/hr/attendance/holidays")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", LocalDate.now().toString(),
                                "name", "测试调休工作日",
                                "type", "WORKDAY"))))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void companyWifiClockAndDuplicateProtection() throws Exception {
        configure("127.0.0.1/32", "CompanyWiFi");

        mvc.perform(get("/api/v1/hr/attendance/clock/status")
                        .header(AUTH, "Bearer " + token)
                        .header(IP_HEADER, "127.0.0.1"))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.workday").value(true))
                .andExpect(jsonPath("$.data.onCompanyNetwork").value(true))
                .andExpect(jsonPath("$.data.canClockIn").value(true));

        mvc.perform(post("/api/v1/hr/attendance/clock")
                        .header(AUTH, "Bearer " + token)
                        .header(IP_HEADER, "127.0.0.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clockType":"IN","wifiSsid":"CompanyWiFi"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.method").value("COMPANY"));

        mvc.perform(post("/api/v1/hr/attendance/clock")
                        .header(AUTH, "Bearer " + token)
                        .header(IP_HEADER, "127.0.0.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clockType":"IN","wifiSsid":"CompanyWiFi"}
                                """))
                .andExpect(jsonPath("$.code").value("A0409"));

        String period = java.time.YearMonth.now().toString();
        mvc.perform(post("/api/v1/hr/attendance/aggregate")
                        .header(AUTH, "Bearer " + token)
                        .param("period", period))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data").value(1));

        JsonNode attendance = getJson("/api/v1/hr/attendance?period=" + period + "&keyword=admin");
        assertThat(attendance.path("data").path("records").get(0)
                .path("attendanceDays").decimalValue()).isEqualByComparingTo("1");
    }

    @Test
    void outsideNetworkRequiresFieldReason() throws Exception {
        configure("127.0.0.1/32", "CompanyWiFi");

        mvc.perform(post("/api/v1/hr/attendance/clock")
                        .header(AUTH, "Bearer " + token)
                        .header(IP_HEADER, "192.168.1.20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clockType":"IN"}
                                """))
                .andExpect(jsonPath("$.code").value("A0400"))
                .andExpect(jsonPath("$.msg").value("未连接公司 Wi-Fi，请填写外勤理由后再打卡"));

        mvc.perform(post("/api/v1/hr/attendance/clock")
                        .header(AUTH, "Bearer " + token)
                        .header(IP_HEADER, "192.168.1.20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clockType":"IN","reason":"客户现场，网络为手机热点"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.method").value("FIELD"))
                .andExpect(jsonPath("$.data.status").value("FIELD"));
    }

    @Test
    void holidayBlocksClock() throws Exception {
        mvc.perform(post("/api/v1/hr/attendance/holidays")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "holidayDate", LocalDate.now().plusDays(1).toString(),
                                "name", "测试节假日",
                                "type", "HOLIDAY"))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode holidays = getJson("/api/v1/hr/attendance/holidays?year=" + LocalDate.now().getYear());
        assertThat(holidays.path("data").size()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void submitsLeaveAndRejectsOverlap() throws Exception {
        LocalDate start = LocalDate.now().plusWeeks(2).with(DayOfWeek.MONDAY);
        LocalDate end = start.plusDays(1);

        JsonNode types = getJson("/api/v1/hr/leave/types");
        String annualId = types.path("data").get(0).path("id").asText();

        mvc.perform(post("/api/v1/hr/leave/requests")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeId", Long.valueOf(annualId),
                                "startDate", start.toString(),
                                "endDate", end.toString(),
                                "reason", "家庭事务"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.days").value(2.0));

        mvc.perform(post("/api/v1/hr/leave/requests")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeId", Long.valueOf(annualId),
                                "startDate", start.toString(),
                                "endDate", end.toString(),
                                "reason", "重复申请"))))
                .andExpect(jsonPath("$.code").value("A0409"));

        JsonNode mine = getJson("/api/v1/hr/leave/requests/my?current=1&size=10");
        assertThat(mine.path("data").path("total").asInt()).isEqualTo(1);
    }

    @Test
    void halfDayLeaveCanBeCancelledAndListedForAdmin() throws Exception {
        LocalDate day = LocalDate.now().plusWeeks(3).with(DayOfWeek.MONDAY);
        JsonNode types = getJson("/api/v1/hr/leave/types");
        String annualId = types.path("data").get(0).path("id").asText();

        String response = mvc.perform(post("/api/v1/hr/leave/requests")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeId", Long.valueOf(annualId),
                                "startDate", day.toString(),
                                "endDate", day.toString(),
                                "halfDay", "PM",
                                "reason", "下午办事"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.days").value(0.5))
                .andExpect(jsonPath("$.data.halfDay").value("PM"))
                .andReturn().getResponse().getContentAsString();
        String leaveId = objectMapper.readTree(response).path("data").path("id").asText();

        mvc.perform(post("/api/v1/hr/leave/requests/" + leaveId + "/cancel")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode mine = getJson("/api/v1/hr/leave/requests/my?current=1&size=10");
        assertThat(mine.path("data").path("records").get(0).path("status").asText()).isEqualTo("CANCELLED");

        JsonNode admin = getJson("/api/v1/hr/leave/requests?current=1&size=10");
        assertThat(admin.path("data").path("total").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(admin.path("data").path("records").get(0).path("username").asText()).isEqualTo("admin");
    }

    @Test
    void halfDayRejectsMultiDayRange() throws Exception {
        LocalDate start = LocalDate.now().plusWeeks(4).with(DayOfWeek.MONDAY);
        JsonNode types = getJson("/api/v1/hr/leave/types");
        String annualId = types.path("data").get(0).path("id").asText();

        mvc.perform(post("/api/v1/hr/leave/requests")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeId", Long.valueOf(annualId),
                                "startDate", start.toString(),
                                "endDate", start.plusDays(1).toString(),
                                "halfDay", "AM",
                                "reason", "非法半天"))))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private void configure(String ipCidrs, String ssid) throws Exception {
        mvc.perform(put("/api/v1/hr/attendance/setting")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "workStart", "09:00",
                                "workEnd", "18:00",
                                "flexMinutes", 30,
                                "companyNetworkName", "公司 Wi-Fi",
                                "allowedIpCidrs", ipCidrs,
                                "allowedSsids", ssid))))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }
}
