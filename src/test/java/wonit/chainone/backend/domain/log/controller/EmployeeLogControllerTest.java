package wonit.chainone.backend.domain.log.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.log.dto.response.EmployeeLogResponse;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.service.EmployeeLogService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = EmployeeLogController.class)
@ContextConfiguration(classes = EmployeeLogControllerTest.TestApplication.class)
@Import({EmployeeLogController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class EmployeeLogControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean EmployeeLogService employeeLogService;

    @Test
    void reviewerCanReadMyLogs() throws Exception {
        when(employeeLogService.myLogs(eq(4), isNull(), any(Jwt.class))).thenReturn(List.of(
                new EmployeeLogResponse(120L, LocalDateTime.of(2026, 11, 21, 14, 3),
                        LogActionType.VIEW_EVALUATION, "LA-31 동진산업(주) · 심사 상세 조회 (사유: 한도 심사)")));

        mockMvc.perform(get("/api/v1/employees/me/logs").param("size", "4")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result[0].logId").value(120))
                .andExpect(jsonPath("$.result[0].actionType").value("VIEW_EVALUATION"))
                .andExpect(jsonPath("$.result[0].content")
                        .value("LA-31 동진산업(주) · 심사 상세 조회 (사유: 한도 심사)"));
    }

    @Test
    void adminCanFilterBySince() throws Exception {
        when(employeeLogService.myLogs(eq(20), eq(LocalDateTime.of(2026, 12, 1, 9, 0)), any(Jwt.class)))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/v1/employees/me/logs").param("since", "2026-12-01T09:00:00")
                        .header("Authorization", bearer("EMPLOYEE", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").isEmpty());
    }

    @Test
    void invalidSinceReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/employees/me/logs").param("since", "2026/12/01")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(employeeLogService);
    }

    @Test
    void nonNumericSizeReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/employees/me/logs").param("size", "four")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(employeeLogService);
    }

    @Test
    void zeroSizeReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/employees/me/logs").param("size", "0")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(employeeLogService);
    }

    @Test
    void companyTokenIsForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/employees/me/logs")
                        .header("Authorization", bearer("COMPANY", "COMPANY")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(employeeLogService);
    }

    @Test
    void missingTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/employees/me/logs"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(employeeLogService);
    }

    private String bearer(String accountType, String role) {
        return "Bearer " + new JwtTokenProvider(jwtEncoder, 60)
                .createAccessToken(accountType, 7L, role);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
