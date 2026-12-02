package wonit.chainone.backend.domain.loan.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.credit.controller.CompanyCreditController;
import wonit.chainone.backend.domain.credit.dto.request.LimitApplyRequest;
import wonit.chainone.backend.domain.credit.dto.response.CompanyGradeResponse;
import wonit.chainone.backend.domain.credit.dto.response.CompanyLimitResponse;
import wonit.chainone.backend.domain.credit.dto.response.LimitApplyResponse;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.service.CompanyGradeService;
import wonit.chainone.backend.domain.credit.service.CompanyLimitService;
import wonit.chainone.backend.domain.loan.dto.response.CompanyLoanResponse;
import wonit.chainone.backend.domain.loan.dto.response.LoanApplyResponse;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.service.CompanyLoanService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = {CompanyLoanController.class, CompanyCreditController.class})
@ContextConfiguration(classes = CompanyFundsControllerTest.TestApplication.class)
@Import({CompanyLoanController.class, CompanyCreditController.class, SecurityConfig.class,
        GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class CompanyFundsControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean CompanyLoanService loanService;
    @MockitoBean CompanyLimitService limitService;
    @MockitoBean CompanyGradeService gradeService;

    @Test
    void companyCanApplyForLoan() throws Exception {
        when(loanService.apply(3L, 2047L)).thenReturn(new LoanApplyResponse(16L, 2047L,
                new BigDecimal("544000000"), LoanStatus.REQUESTED, LocalDateTime.of(2026, 11, 30, 10, 40)));

        mockMvc.perform(post("/api/v1/companies/loans").header("Authorization", companyToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":2047}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result.loanId").value(16))
                .andExpect(jsonPath("$.result.loanAmount").value(544000000))
                .andExpect(jsonPath("$.result.status").value("REQUESTED"));
    }

    @Test
    void loanApplicationWithoutOrderIdIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/companies/loans").header("Authorization", companyToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(loanService);
    }

    @Test
    void companyCanReadLoansLimitsAndGrade() throws Exception {
        when(loanService.myLoans(3L)).thenReturn(List.of(new CompanyLoanResponse(12L, 2026L, "PO-2026",
                "도어 트림 패널", new BigDecimal("600000000"), LoanStatus.EXECUTED,
                LocalDateTime.of(2026, 11, 4, 10, 0), null, null, null)));
        when(limitService.myLimits(3L)).thenReturn(List.of(new CompanyLimitResponse(12L, "세원기공(주)", null,
                CompanyLimitResponse.NONE, null, null, null, null)));
        when(gradeService.myGrade(3L)).thenReturn(new CompanyGradeResponse(40L, GradeStatus.STABLE,
                new BigDecimal("0.012"), 15, LocalDateTime.of(2026, 11, 1, 0, 0), GradeTriggerType.MONTHLY,
                List.of(new CompanyGradeResponse.Reason("연체 없음", "good"))));

        mockMvc.perform(get("/api/v1/companies/loans").header("Authorization", companyToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].orderNumber").value("PO-2026"));
        mockMvc.perform(get("/api/v1/companies/limit-applications").header("Authorization", companyToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].status").value("NONE"));
        mockMvc.perform(get("/api/v1/companies/grade").header("Authorization", companyToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.gradeId").value(40))
                .andExpect(jsonPath("$.result.reasons[0].kind").value("good"));
    }

    @Test
    void companyCanApplyForLimit() throws Exception {
        when(limitService.apply(eq(3L), any(LimitApplyRequest.class))).thenReturn(new LimitApplyResponse(33L,
                LimitApplicationStatus.SUBMITTED, LocalDateTime.of(2026, 11, 30, 11, 0)));

        mockMvc.perform(post("/api/v1/companies/limit-applications").header("Authorization", companyToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buyerCompanyId\":12,\"accountId\":3,\"termIds\":[6,7]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.limitApplicationId").value(33))
                .andExpect(jsonPath("$.result.status").value("SUBMITTED"));
    }

    @Test
    void limitApplicationWithoutTermsIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/companies/limit-applications").header("Authorization", companyToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buyerCompanyId\":12,\"accountId\":3,\"termIds\":[]}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(limitService);
    }

    @Test
    void employeeTokenIsForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/companies/grade").header("Authorization", "Bearer "
                        + new JwtTokenProvider(jwtEncoder, 60).createAccessToken("EMPLOYEE", 7L, "REVIEWER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(gradeService);
    }

    @Test
    void missingTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/companies/loans"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(loanService);
    }

    private String companyToken() {
        return "Bearer " + new JwtTokenProvider(jwtEncoder, 60).createAccessToken("COMPANY", 3L, "COMPANY");
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
