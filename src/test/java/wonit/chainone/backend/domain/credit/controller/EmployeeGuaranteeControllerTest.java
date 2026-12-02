package wonit.chainone.backend.domain.credit.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.credit.dto.request.GuaranteeResultRequest;
import wonit.chainone.backend.domain.credit.dto.response.GuaranteeResultResponse;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.exception.GuaranteeErrorCode;
import wonit.chainone.backend.domain.credit.service.GuaranteeResultService;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@WebMvcTest(controllers = EmployeeGuaranteeController.class)
@ContextConfiguration(classes = EmployeeGuaranteeControllerTest.TestApplication.class)
@Import({EmployeeGuaranteeController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class EmployeeGuaranteeControllerTest {
    private static final String URL = "/api/v1/employees/limit-applications/29/guarantee";
    private static final String APPROVE_BODY = """
            {"approved":true,"approvedAmount":500000000,"startDate":"2026-11-23","endDate":"2027-11-22","reason":null}
            """;

    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean GuaranteeResultService guaranteeResultService;

    @Test
    void reviewerCanApproveGuarantee() throws Exception {
        when(guaranteeResultService.record(eq(29L), argThat((GuaranteeResultRequest request) ->
                request.approved() && request.approvedAmount().compareTo(new BigDecimal("500000000")) == 0
                        && LocalDate.of(2027, 11, 22).equals(request.endDate())), any(Jwt.class)))
                .thenReturn(new GuaranteeResultResponse(29L, LimitApplicationStatus.APPROVED, 12L,
                        new BigDecimal("500000000"), LocalDate.of(2026, 11, 23), LocalDate.of(2027, 11, 22)));

        mockMvc.perform(post(URL).header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON).content(APPROVE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.status").value("APPROVED"))
                .andExpect(jsonPath("$.result.creditLimitId").value(12))
                .andExpect(jsonPath("$.result.endDate").value("2027-11-22"));
    }

    @Test
    void approvedFieldIsRequired() throws Exception {
        mockMvc.perform(post(URL).header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approvedAmount\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(guaranteeResultService);
    }

    @Test
    void serviceErrorsMapToStatus() throws Exception {
        when(guaranteeResultService.record(eq(29L), any(GuaranteeResultRequest.class), any(Jwt.class)))
                .thenThrow(new GeneralException(GuaranteeErrorCode.NOT_PENDING_GUARANTEE));
        mockMvc.perform(post(URL).header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approved\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LIMIT_APPLICATION_4091"));
    }

    @Test
    void adminIsDeniedByService() throws Exception {
        when(guaranteeResultService.record(eq(29L), any(GuaranteeResultRequest.class), any(Jwt.class)))
                .thenThrow(new GeneralException(AuthErrorCode.ACCESS_DENIED));
        mockMvc.perform(post(URL).header("Authorization", bearer("EMPLOYEE", "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approved\":false}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void requiresEmployeeToken() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(APPROVE_BODY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(URL).header("Authorization", bearer("COMPANY", "COMPANY"))
                        .contentType(MediaType.APPLICATION_JSON).content(APPROVE_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(guaranteeResultService);
    }

    private String bearer(String accountType, String role) {
        return "Bearer " + new JwtTokenProvider(jwtEncoder, 60).createAccessToken(accountType, 7L, role);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
