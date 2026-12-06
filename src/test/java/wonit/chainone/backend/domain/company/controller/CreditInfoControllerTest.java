package wonit.chainone.backend.domain.company.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.company.dto.request.CreditInfoUpdateRequest;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoLogResponse;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoResponse;
import wonit.chainone.backend.domain.company.exception.CreditInfoErrorCode;
import wonit.chainone.backend.domain.company.service.CreditInfoService;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = CreditInfoController.class)
@ContextConfiguration(classes = CreditInfoControllerTest.TestApplication.class)
@Import({CreditInfoController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class CreditInfoControllerTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean CreditInfoService creditInfoService;

    @Test
    void reviewerGetsCreditInfoList() throws Exception {
        when(creditInfoService.getCreditInfos(null, "EXCLUDED", null)).thenReturn(List.of(
                new CreditInfoResponse(41L, 4L, "동진산업(주)", GradeStatus.EXCLUDED, new BigDecimal("0.094"),
                        3, new BigDecimal("900000000"), new BigDecimal("340.00"),
                        false, true, null)));

        mockMvc.perform(get("/api/v1/credit-infos")
                        .param("gradeStatus", "EXCLUDED")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result[0].creditInfoId").value(41))
                .andExpect(jsonPath("$.result[0].companyId").value(4))
                .andExpect(jsonPath("$.result[0].companyName").value("동진산업(주)"))
                .andExpect(jsonPath("$.result[0].gradeStatus").value("EXCLUDED"))
                .andExpect(jsonPath("$.result[0].defaultProbability").value(0.094))
                .andExpect(jsonPath("$.result[0].businessYears").value(3))
                .andExpect(jsonPath("$.result[0].revenue").value(900000000))
                .andExpect(jsonPath("$.result[0].debtRatio").value(340.00))
                .andExpect(jsonPath("$.result[0].hasDelinquency").value(false))
                .andExpect(jsonPath("$.result[0].hasTaxArrears").value(true))
                .andExpect(jsonPath("$.result[0].hasBankruptcy").value(nullValue()));
        verify(creditInfoService).getCreditInfos(null, "EXCLUDED", null);
    }

    @Test
    void nonReviewerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/credit-infos")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_COMPANY"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void missingTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/credit-infos"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidQueryReturnsBadRequest() throws Exception {
        when(creditInfoService.getCreditInfos(null, "GOOD", null))
                .thenThrow(new GeneralException(CreditInfoErrorCode.INVALID_GRADE_STATUS));

        mockMvc.perform(get("/api/v1/credit-infos")
                        .param("gradeStatus", "GOOD")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_GRADE_STATUS"));
    }

    @Test
    void reviewerUpdatesCreditInfo() throws Exception {
        when(creditInfoService.updateCreditInfo(eq(4L), eq(7L), any(CreditInfoUpdateRequest.class))).thenReturn(
                new CreditInfoResponse(42L, 4L, "동진산업(주)", GradeStatus.EXCLUDED, new BigDecimal("0.094"),
                        3, new BigDecimal("900000000"), new BigDecimal("340.00"), false, true, false));

        mockMvc.perform(post("/api/v1/companies/4/credit-infos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hasTaxArrears":true,"reason":"국세청 체납 확인 (11-20)"}
                                """)
                        .with(jwt().jwt(token -> token.subject("EMPLOYEE:7"))
                                .authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.result.creditInfoId").value(42))
                .andExpect(jsonPath("$.result.hasTaxArrears").value(true));
        verify(creditInfoService).updateCreditInfo(eq(4L), eq(7L), any(CreditInfoUpdateRequest.class));
    }

    @Test
    void updateWithoutReasonReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/companies/4/credit-infos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hasTaxArrears":true,"reason":" "}
                                """)
                        .with(jwt().jwt(token -> token.subject("EMPLOYEE:7"))
                                .authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
        verify(creditInfoService, never()).updateCreditInfo(any(), any(), any());
    }

    @Test
    void updateWithNegativeValueReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/companies/4/credit-infos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"revenue":-1,"reason":"사유"}
                                """)
                        .with(jwt().jwt(token -> token.subject("EMPLOYEE:7"))
                                .authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
    }

    @Test
    void nonReviewerCannotUpdate() throws Exception {
        mockMvc.perform(post("/api/v1/companies/4/credit-infos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hasTaxArrears":true,"reason":"사유"}
                                """)
                        .with(jwt().jwt(token -> token.subject("COMPANY:4"))
                                .authorities(new SimpleGrantedAuthority("ROLE_COMPANY"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void reviewerGetsCreditInfoLogs() throws Exception {
        when(creditInfoService.getCreditInfoLogs("동진", null, "2026-11-01", null)).thenReturn(List.of(
                new CreditInfoLogResponse(118L, java.time.LocalDateTime.of(2026, 11, 20, 9, 31), 4L, "동진산업(주)",
                        "김하늘", "세금 체납 없음 → 있음", "국세청 체납 확인 (11-20)")));

        mockMvc.perform(get("/api/v1/credit-infos/logs")
                        .param("companyName", "동진")
                        .param("from", "2026-11-01")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].logId").value(118))
                .andExpect(jsonPath("$.result[0].createdAt").value("2026-11-20T09:31:00"))
                .andExpect(jsonPath("$.result[0].companyName").value("동진산업(주)"))
                .andExpect(jsonPath("$.result[0].employeeName").value("김하늘"))
                .andExpect(jsonPath("$.result[0].content").value("세금 체납 없음 → 있음"))
                .andExpect(jsonPath("$.result[0].reason").value("국세청 체납 확인 (11-20)"));
    }

    @Test
    void nonReviewerCannotGetCreditInfoLogs() throws Exception {
        mockMvc.perform(get("/api/v1/credit-infos/logs")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_COMPANY"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
